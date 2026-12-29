package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.boss.FakeKataGo.Says;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Puzzle;
import featurecat.lizzie.study.StudyQuery;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class TailFightTest {
  static final int RIGHT = 20;
  static final int BAIT = 30;

  private final List<Event> events = new ArrayList<>();
  private FakeKataGo kataGo;

  static Trick trick(int number, boolean honest) {
    GameMetadata info =
        new GameMetadata("B", "W", "", "", "2026-12-27", "", "", "", "", 9, 9, "", 6.5, 0, "");
    PlayedGame game =
        new PlayedGame(
            "g" + number,
            info,
            new GoPosition(9, 9),
            new int[] {40, 41},
            new boolean[] {true, false});
    Puzzle puzzle =
        new Puzzle(
            game, List.of(RIGHT), List.of("C7"), 6, 2000 + number, Puzzle.Phase.OPENING, false);
    return honest
        ? new Trick(puzzle, RIGHT, 0, List.of(), false)
        : new Trick(puzzle, BAIT, 6, List.of("D6", "C7"), false);
  }

  private static List<Trick> nine() {
    List<Trick> tricks = new ArrayList<>();
    for (int i = 0; i < 9; i++) tricks.add(trick(i, i == 4));
    return tricks;
  }

  private TailFight fight(List<Trick> tricks, Function<StudyQuery, Says> mind) {
    kataGo = new FakeKataGo(mind);
    TailFight fight = new TailFight(tricks, 20, kataGo.engine, kataGo::hands, 10);
    fight.listen(events::add);
    return fight;
  }

  private TailFight fight() {
    return fight(
        nine(),
        q -> {
          throw new AssertionError("nobody has to be asked about a move that is known");
        });
  }

  private static void answer(TailFight fight, int point) {
    assertTrue(fight.play(point));
    fight.go();
  }

  private long count(Class<? extends Event> kind) {
    return events.stream().filter(kind::isInstance).count();
  }

  private <T extends Event> T last(Class<T> kind) {
    return kind.cast(events.stream().filter(kind::isInstance).reduce((a, b) -> b).orElseThrow());
  }

  @Test
  void theFirstOfferCanBeShownBeforeTheFightBegins() {
    TailFight fight = fight();
    assertEquals(41, fight.last());
    assertTrue(fight.isBlack());
    assertEquals(GoPosition.BLACK, fight.position().get(40));
    assertFalse(fight.play(RIGHT), "not yet");
  }

  @Test
  void nineRightAnswersTakeNineTails() {
    TailFight fight = fight();
    fight.start();
    for (int i = 0; i < 9; i++) {
      assertEquals(9 - i, fight.tails());
      answer(fight, RIGHT);
    }
    assertEquals(new Event.End(true, Event.Why.REACHED), last(Event.End.class));
    assertEquals(Fight.State.WON, fight.state());
    assertEquals(1, fight.progress(), 1e-9);
    assertEquals(2, count(Event.Stage.class));
    assertTrue(fight.result(Instant.EPOCH, "", 1).ok());
    assertEquals("fox", fight.result(Instant.EPOCH, "", 1).answer());
    assertEquals("3", fight.result(Instant.EPOCH, "", 1).right());
  }

  @Test
  void anOfferThatWorkedComesBackAtTheEnd() {
    List<Trick> tricks = nine();
    TailFight fight = fight(tricks, q -> null);
    fight.start();
    assertTrue(fight.play(BAIT));
    Event.Fooled fooled = last(Event.Fooled.class);
    assertEquals(List.of("D6", "C7"), fooled.line());
    assertEquals(6, fooled.lost(), 1e-9);
    assertEquals(9, fight.tails());
    fight.go();
    for (int i = 0; i < 8; i++) {
      assertFalse(fight.isAgain());
      answer(fight, RIGHT);
    }
    assertTrue(fight.isAgain());
    assertEquals(tricks.get(0), fight.trick());
    answer(fight, RIGHT);
    assertEquals(Fight.State.WON, fight.state());
    assertEquals(2, fight.marks(), "fooled once");
  }

  @Test
  void theFifthMissEndsIt() {
    TailFight fight = fight();
    fight.start();
    for (int i = 0; i < 4; i++) answer(fight, BAIT);
    assertEquals(Fight.State.YOURS, fight.state());
    assertTrue(fight.trick().isHonest());
    answer(fight, RIGHT);
    answer(fight, BAIT);
    assertEquals(new Event.End(false, Event.Why.REACHED), last(Event.End.class));
    assertEquals(5, fight.misses().size());
    assertFalse(fight.play(RIGHT));
  }

  @Test
  void kataGoLooksAtAMoveNobodyKnows() throws Exception {
    // A9 is nearly as good as the best move, and J9 far from it.
    TailFight fight =
        fight(
            nine(),
            q -> {
              String only =
                  String.valueOf(kataGo.asked.get(kataGo.asked.size() - 1).opt("allowMoves"));
              double lead = only.contains("A9") ? 4.2 : only.contains("J9") ? -3 : 5;
              return new Says(0, 0, List.of(only.contains("J9") ? "J9" : "C7"), List.of(lead));
            });
    fight.start();
    assertTrue(fight.play(0));
    assertEquals(Fight.State.LOOKING, fight.state());
    assertFalse(fight.play(RIGHT), "one move at a time");
    kataGo.until(() -> fight.state() == Fight.State.THEIRS);
    assertEquals(1, count(Event.Tail.class));
    fight.go();
    assertTrue(fight.play(8));
    kataGo.until(() -> fight.state() == Fight.State.THEIRS);
    assertEquals(8, last(Event.Fooled.class).lost(), 1e-9);
    assertEquals(List.of("J9"), last(Event.Fooled.class).line());
  }

  @Test
  void aLostAnswerCanBeAskedForAgain() throws Exception {
    boolean[] broken = {true};
    TailFight fight =
        fight(
            nine(),
            q -> {
              if (broken[0]) throw new IllegalStateException("no card");
              return new Says(0, 0, List.of("C7"), List.of(5.0));
            });
    fight.start();
    fight.play(0);
    kataGo.until(() -> count(Event.Failed.class) == 1);
    broken[0] = false;
    fight.again();
    kataGo.until(() -> count(Event.Tail.class) == 1);
  }

  @Test
  void aFightThatWasLeftGoesOnWhereItStood() {
    TailFight fight = fight();
    fight.start();
    answer(fight, BAIT);
    answer(fight, RIGHT);
    JSONObject saved = new JSONObject(fight.json().toString());
    TailFight later = TailFight.read(saved, kataGo.engine, kataGo::hands, 10);
    later.start();
    assertEquals(fight.trick().id(), later.trick().id());
    assertEquals(8, later.tails());
    assertEquals(1, later.misses().size());
    for (int i = 0; i < 7; i++) answer(later, RIGHT);
    assertTrue(later.isAgain());
    answer(later, RIGHT);
    assertEquals(Fight.State.WON, later.state());
  }

  @Test
  void everyAnswerCanBeWrittenDown() {
    TailFight fight = fight();
    fight.start();
    fight.play(BAIT);
    var wrong = fight.answered(Instant.EPOCH, "", 7);
    assertFalse(wrong.ok());
    assertEquals("g0:2", wrong.game());
    assertEquals("D6", wrong.answer());
    assertEquals("C7", wrong.right());
    assertEquals(2000, wrong.level());
    fight.go();
    fight.play(RIGHT);
    assertTrue(fight.answered(Instant.EPOCH, "", 7).ok());
  }
}
