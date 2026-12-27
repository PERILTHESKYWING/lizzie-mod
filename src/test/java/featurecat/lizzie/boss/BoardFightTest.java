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
  }

  @Test
  void theDragonIsDeadWhenItCannotLiveEvenIfItMovesFirst() throws Exception {
    BoardFight fight =
        fight(
            challenge(Boss.DRAGON, true),
            q -> {
              // White's dragon lives until Black has played at A9.
              double white = q.position().get(0) == GoPosition.EMPTY ? 0.2 : -0.95;
              double lead = q.blackToMove() ? 10 : -10;
              return new Says(lead, q.blackToMove() ? -white : white, List.of("C3"), List.of(lead));
            });
    fight.start();
    fight.play(0);
    kataGo.until(() -> has(Event.Blow.class));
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
  void theTigerHasItsPreyWhenNothingHelpsAnyMore() throws Exception {
    BoardFight fight =
        fight(
            challenge(Boss.TIGER, false),
            q -> {
              double lead = q.blackToMove() ? 10 : -10;
              return new Says(lead, q.blackToMove() ? 0.97 : -0.97, List.of("C3"), List.of(lead));
            });
    fight.start();
    kataGo.until(() -> has(Event.End.class));
    assertEquals(new Event.End(false, Event.Why.REACHED), last(Event.End.class));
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
