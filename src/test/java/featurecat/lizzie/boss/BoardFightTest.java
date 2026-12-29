package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.boss.FakeKataGo.Says;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyQuery;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class BoardFightTest {
  private final List<Event> events = new ArrayList<>();
  private FakeKataGo kataGo;

  static Challenge challenge(Boss boss, boolean black) {
    GoPosition start = new GoPosition(9, 9);
    GameMetadata info =
        new GameMetadata("B", "W", "", "", "2026-12-27", "", "", "", "", 9, 9, "", 6.5, 0, "");
    PlayedGame game =
        new PlayedGame("g", info, start, new int[] {40, 41}, new boolean[] {true, false});
    return new Challenge(
        boss,
        game,
        black,
        true,
        boss.isLife() ? Set.of(41) : Set.of(),
        6.5,
        false,
        boss == Boss.IMMORTAL ? 24 : 20,
        50,
        false);
  }

  private BoardFight fight(Challenge challenge, Function<StudyQuery, Says> mind) {
    kataGo = new FakeKataGo(mind);
    BoardFight fight = new BoardFight(challenge, kataGo.engine, kataGo::hands, () -> 0.5, 10);
    fight.listen(events::add);
    return fight;
  }

  private <T extends Event> T last(Class<T> kind) {
    return kind.cast(events.stream().filter(kind::isInstance).reduce((a, b) -> b).orElseThrow());
  }

  private boolean has(Class<? extends Event> kind) {
    return events.stream().anyMatch(kind::isInstance);
  }

  /** The player leads by {@code lead}, whoever moves; C3 is best and E9 8 points worse. */
  private static Says even(StudyQuery query, double lead) {
    double mine = query.blackToMove() ? lead : -lead;
    return new Says(mine, 0, List.of("C3", "E9"), List.of(mine, mine - 8));
  }

  @Test
  void theBossWaitsUntilTheStageIsDone() throws Exception {
    BoardFight fight = fight(challenge(Boss.TORTOISE, true), query -> even(query, -5));
    fight.start();
    assertTrue(fight.play(0));
    assertFalse(fight.play(1), "one move at a time");
    kataGo.until(() -> has(Event.Blow.class));
    assertEquals(Fight.State.THEIRS, fight.state());
    assertFalse(has(Event.Reply.class));
    fight.go();
    assertTrue(has(Event.Reply.class));
    assertEquals(Fight.State.YOURS, fight.state());
    assertEquals(4, stones(fight.position()));
  }

  @Test
  void aMoveThatCostsPointsIsAMistakeAndTheBarFalls() throws Exception {
    BoardFight fight =
        fight(challenge(Boss.TORTOISE, true), q -> even(q, q.moveCount() == 0 ? -5 : -10));
    fight.start();
    fight.play(0);
    kataGo.until(() -> has(Event.Blow.class));
    Event.Blow blow = last(Event.Blow.class);
    assertEquals(Grade.MISTAKE, blow.turn().grade());
    assertEquals(5, blow.turn().lost(), 1e-9);
    assertEquals(-5, blow.from(), 1e-9);
    assertEquals(-10, blow.to(), 1e-9);
    assertEquals(blow.turn(), fight.turningPoint());
    assertEquals(List.of(true, true, false), fight.earned().stream().map(Earned::got).toList());
  }

  @Test
  void theOnlyGoodMoveIsToldApart() throws Exception {
    BoardFight fight = fight(challenge(Boss.TORTOISE, true), q -> even(q, -5));
    fight.start();
    fight.play(StudyQuery.point("C3", 9, 9));
    kataGo.until(() -> has(Event.Blow.class));
    assertEquals(Grade.ONLY, last(Event.Blow.class).turn().grade());
    assertNull(fight.turningPoint());
  }

  @Test
  void whatTheBossGivesAwayIsOpenUntilThePlayerTakesIt() throws Exception {
    // The boss's first answer gives six points away, and the player takes them.
    BoardFight fight =
        fight(challenge(Boss.TORTOISE, true), q -> even(q, q.moveCount() < 2 ? -9 : -3));
    fight.start();
    fight.play(0);
    kataGo.until(() -> has(Event.Blow.class));
    fight.go();
    int before = events.size();
    kataGo.until(() -> events.size() > before);
    assertEquals(6, last(Event.Look.class).open(), 1e-9);
    assertEquals(-9, fight.bar(), 1e-9, "the bar waits for the player's stone");
    fight.play(1);
    kataGo.until(() -> last(Event.Blow.class).from() == -9 && fight.bar() == -3);
    assertTrue(fight.progress() > 0);
    assertEquals(List.of(new BoardFight.Gain(1, 6)), fight.gains(), "that move won points");
  }

  @Test
  void theMovesThatWonAreThoseThatBroughtTheMostInTheirOrder() throws Exception {
    // Black's moves are at 1, 3, 5, ... plies: they bring 3, 0, 5, 2 and 4 points.
    double[] lead = {-15, -12, -12, -7, -5, -1};
    BoardFight fight =
        fight(challenge(Boss.TORTOISE, true), q -> even(q, lead[(q.moveCount() + 1) / 2]));
    fight.start();
    int[] points = new int[5];
    for (int i = 0; i < points.length; i++) {
      if (fight.state() == Fight.State.THEIRS) fight.go();
      points[i] = free(fight);
      play(fight, points[i]);
    }
    assertEquals(
        List.of(points[0], points[2], points[4]),
        fight.gains().stream().map(BoardFight.Gain::point).toList());

    fight.go();
    // Another day the bar begins where it stood, and what was won before is not won again.
    BoardFight again = fight(challenge(Boss.TORTOISE, true), q -> even(q, -1));
    again.resume(fight.json());
    again.start();
    kataGo.until(() -> again.state() == Fight.State.YOURS);
    play(again, free(again));
    assertEquals(List.of(), again.gains());
  }

  /** A point where the player can play, whatever the boss has done. */
  private static int free(BoardFight fight) {
    int point = 0;
    while (!fight.position().isLegal(point, GoPosition.BLACK)) point++;
    return point;
  }

  /** The Dragon lives until Black has played at A9; it is White's, and the group stays alive. */
  private static Says dragon(StudyQuery q) {
    double white = q.position().get(0) == GoPosition.EMPTY ? 0.2 : -0.95;
    double lead = q.blackToMove() ? 10 : -10;
    return new Says(lead, q.blackToMove() ? -white : white, List.of("C3"), List.of(lead));
  }

  /** Plays at each of the points, and lets the boss answer all but the last one. */
  private void play(BoardFight fight, int... points) throws Exception {
    if (fight.turns().isEmpty()) kataGo.until(() -> fight.state() == Fight.State.YOURS);
    for (int point : points) {
      if (fight.state() == Fight.State.THEIRS) fight.go();
      int before = fight.turns().size();
      assertTrue(fight.play(point), "at " + point);
      kataGo.until(() -> fight.turns().size() > before);
    }
  }

  @Test
  void theDragonIsDeadWhenItStaysDead() throws Exception {
    BoardFight fight = fight(challenge(Boss.DRAGON, true), BoardFightTest::dragon);
    fight.start();
    play(fight, 1, 0);
    assertEquals(1, fight.held(), "the first move did not kill it");
    assertEquals(2, fight.toHold());
    assertEquals(1 / 3.0, fight.progress(), 1e-9);
    assertEquals(new Event.Stage(1), last(Event.Stage.class));
    play(fight, 2);
    assertFalse(kataGo.asked.stream().anyMatch(q -> q.getInt("maxVisits") == 40));
    assertFalse(has(Event.Twice.class));
    play(fight, 3);
    assertTrue(has(Event.Twice.class), "the player hears that it may be over");
    assertFalse(has(Event.End.class), "the stage shows the last blow first");
    assertTrue(
        kataGo.asked.stream().anyMatch(q -> q.getInt("maxVisits") == 40), "a longer look first");
    fight.go();
    assertEquals(new Event.End(true, Event.Why.REACHED), last(Event.End.class));
    assertEquals(Fight.State.WON, fight.state());
    assertEquals(1, fight.progress(), 1e-9);
    assertTrue(fight.result(Instant.EPOCH, "n", 5).ok());
    assertEquals("dragon", fight.result(Instant.EPOCH, "n", 5).answer());
  }

  @Test
  void aGroupThatIsInDangerAgainHasToHoldAnew() throws Exception {
    // White's group of the Tiger lives, but not after White has played at A9.
    BoardFight fight =
        fight(
            challenge(Boss.TIGER, false),
            q -> {
              double white = q.position().get(0) == GoPosition.EMPTY ? 0.95 : 0;
              double lead = q.blackToMove() ? -10 : 10;
              return new Says(lead, q.blackToMove() ? -white : white, List.of("C3"), List.of(lead));
            });
    fight.start();
    play(fight, 1, 2);
    assertEquals(2, fight.held());
    BoardFight later =
        new BoardFight(challenge(Boss.TIGER, false), kataGo.engine, kataGo::hands, () -> 0.5, 10);
    later.resume(new JSONObject(fight.json().toString()));
    assertEquals(1, later.held(), "the last move is played again");
    play(fight, 0);
    assertEquals(0, fight.held());
    assertEquals(2, fight.heldBefore());
    assertEquals(0.5, fight.bar(), 1e-9);
    assertEquals(0.975, fight.best(), 1e-9, "what another move would have kept");
    assertEquals(Grade.BLUNDER, last(Event.Blow.class).turn().grade());
    assertEquals(0, fight.turningPoint().point());
    assertEquals(2, fight.marks());
    fight.back();
    assertEquals(2, fight.held());
    assertEquals(2, fight.marks());
    assertFalse(fight.earned().get(1).got(), "a move was taken back");
    assertEquals(0.975, fight.bar(), 1e-9);
  }

  @Test
  void theBarOnlyMovesWhenThePlayerLosesSomething() throws Exception {
    // Every move of the boss threatens the group, and every move of the player answers.
    BoardFight fight =
        fight(
            challenge(Boss.TIGER, false),
            q -> {
              boolean threatened = q.moveCount() % 2 == 0;
              double white = q.lastPoint() < 0 && threatened ? -0.9 : 0.9;
              double lead = q.blackToMove() ? -10 : 10;
              return new Says(lead, q.blackToMove() ? -white : white, List.of("C3"), List.of(lead));
            });
    fight.start();
    play(fight, 0);
    double bar = fight.bar();
    assertEquals(0.95, bar, 1e-9);
    play(fight, 1, 2);
    assertEquals(bar, fight.bar(), 1e-9);
    assertTrue(events.stream().noneMatch(e -> e instanceof Event.Look l && l.open() != 0));
  }

  @Test
  void theBossOnlyLooksAtMovesNearTheGroupUnlessAKoIsOn() throws Exception {
    BoardFight fight = fight(challenge(Boss.TIGER, false), q -> even(q, 1));
    fight.start();
    play(fight, 0);
    // The group is the stone at F5.
    for (JSONObject asked : kataGo.asked) {
      JSONArray only = asked.getJSONArray("allowMoves").getJSONObject(0).getJSONArray("moves");
      List<Object> moves = only.toList();
      assertTrue(moves.contains("C4") && moves.contains("H8"), moves.toString());
      assertFalse(moves.contains("A9") || moves.contains("B5"), moves.toString());
    }
    assertTrue(kataGo.asked.size() >= 3, "with the player, without them, and after their move");

    GoPosition ko = challenge(Boss.TIGER, false).position();
    StudyQuery query = challenge(Boss.TIGER, false).query();
    assertTrue(Near.ask(query, ko, Set.of(41)).json().has("allowMoves"));
    assertFalse(Near.ask(query, ko, Set.of()).json().has("allowMoves"), "a fight for points");
  }

  @Test
  void aThreatThatNoMoveAnswersInFullIsAnnounced() throws Exception {
    // The group lives after White's first move, and Black's answer to it makes it hang.
    BoardFight fight =
        fight(
            challenge(Boss.TIGER, false),
            q -> {
              double white = q.moveCount() < 3 ? 0.9 : 0;
              double lead = q.blackToMove() ? -10 : 10;
              return new Says(lead, q.blackToMove() ? -white : white, List.of("C3"), List.of(lead));
            });
    fight.start();
    play(fight, 0);
    assertEquals(1, fight.held());
    int before = events.size();
    fight.go();
    kataGo.until(() -> events.size() > before + 1);
    assertEquals(0.45, last(Event.Look.class).threat(), 1e-9);
    assertEquals(0, last(Event.Look.class).open(), 1e-9);
  }

  @Test
  void beingFarAheadIsSaidOnceAndNotAfterABlunder() throws Exception {
    // Black leads by 4 of the 5 points that count as all the way, and once gives away 8.
    BoardFight fight =
        fight(
            challenge(Boss.MONKEY, true),
            q -> even(q, q.moveCount() < 1 ? 0 : q.moveCount() == 3 ? 3.5 : 11));
    fight.start();
    play(fight, 1);
    long said = events.stream().filter(Event.Stage.class::isInstance).count();
    play(fight, 2, 3, 4);
    assertEquals(1, said);
    assertEquals(1, events.stream().filter(Event.Stage.class::isInstance).count());
  }

  private BoardFight prey(double lead) throws Exception {
    BoardFight fight =
        fight(
            challenge(Boss.TIGER, false),
            q -> {
              double mine = q.blackToMove() ? -lead : lead;
              return new Says(mine, q.blackToMove() ? 0.97 : -0.97, List.of("C3"), List.of(mine));
            });
    fight.start();
    kataGo.until(() -> has(Event.End.class));
    return fight;
  }

  @Test
  void theTigerHasItsPreyWhenNothingHelpsAnyMore() throws Exception {
    prey(-10);
    assertEquals(new Event.End(false, Event.Why.REACHED), last(Event.End.class));
  }

  @Test
  void aGroupThatWasTradedForMoreIsNoLoss() throws Exception {
    prey(10);
    assertEquals(new Event.End(true, Event.Why.TRADED), last(Event.End.class));
  }

  @Test
  void onceAFightAMoveCanBeTakenBack() throws Exception {
    BoardFight fight = fight(challenge(Boss.MONKEY, true), q -> even(q, 1));
    fight.start();
    assertFalse(fight.canGoBack());
    fight.play(0);
    kataGo.until(() -> has(Event.Blow.class));
    fight.go();
    fight.back();
    assertEquals(2, stones(fight.position()));
    assertTrue(has(Event.Back.class));
    fight.play(1);
    kataGo.until(() -> fight.turns().size() == 1);
    assertFalse(fight.canGoBack());
  }

  @Test
  void aFightThatWasLeftGoesOnWhereItStood() throws Exception {
    BoardFight fight = fight(challenge(Boss.RIVAL, true), q -> even(q, -2));
    fight.start();
    fight.play(0);
    kataGo.until(() -> has(Event.Blow.class));
    fight.go();
    JSONObject saved = new JSONObject(fight.json().toString());
    Challenge read = Challenge.read(saved.getJSONObject("challenge"));
    BoardFight later = fight(read, q -> even(q, -2));
    later.resume(saved);
    later.start();
    assertEquals(Fight.State.YOURS, later.state());
    assertEquals(stones(fight.position()), stones(later.position()));
    assertEquals(fight.last(), later.last());
    assertEquals(fight.bar(), later.bar(), 1e-9);
    assertEquals(fight.challenge().id(), later.challenge().id());
  }

  @Test
  void aBossWithTheFirstMovePlaysIt() throws Exception {
    BoardFight fight = fight(challenge(Boss.IMMORTAL, false), q -> even(q, 1));
    fight.start();
    kataGo.until(() -> has(Event.Reply.class));
    assertEquals("C3", StudyQuery.name(last(Event.Reply.class).point(), 9, 9));
    assertEquals(Fight.State.YOURS, fight.state());
  }

  @Test
  void aLostAnswerCanBeAskedForAgain() throws Exception {
    boolean[] broken = {true};
    BoardFight fight =
        fight(
            challenge(Boss.MONKEY, true),
            q -> {
              if (broken[0]) throw new IllegalStateException("no card");
              return even(q, 0);
            });
    fight.start();
    fight.play(0);
    kataGo.until(() -> has(Event.Failed.class));
    assertInstanceOf(IllegalStateException.class, last(Event.Failed.class).why());
    broken[0] = false;
    fight.again();
    kataGo.until(() -> has(Event.Blow.class));
  }

  private static int stones(GoPosition position) {
    int count = 0;
    for (byte cell : position.copyCells()) if (cell != GoPosition.EMPTY) count++;
    return count;
  }
}
