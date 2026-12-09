package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class GrillFightTest {
  private static GrillFight.Position searched(int visits, GrillFight.Candidate... candidates) {
    return new GrillFight.Position(visits, 50, 0, true, List.of(candidates));
  }

  private static GrillFight.Candidate move(String name, double winrate, double lead) {
    return new GrillFight.Candidate(name, 300, winrate, lead);
  }

  @Test
  void movesWithinThreeLinesAreOneFight() {
    assertTrue(GrillFight.local(new int[] {15, 15}, new int[] {16, 16}));
    assertTrue(GrillFight.local(new int[] {3, 3}, new int[] {6, 0}));
    assertFalse(GrillFight.local(new int[] {3, 3}, new int[] {7, 3}));
    assertFalse(GrillFight.local(null, new int[] {7, 3}));
  }

  @Test
  void theReplyComesFromTheSearchAfterTheAnswerOrElseFromTheLine() {
    GrillFight.Position after = searched(400, move("R3", 60, 2), move("K10", 55, 1));
    assertEquals(Optional.of("R3"), GrillFight.reply(after, List.of("Q4", "S5")));
    GrillFight.Position barely = searched(10, move("K10", 60, 2));
    assertEquals(Optional.of("S5"), GrillFight.reply(barely, List.of("Q4", "s5")));
    assertEquals(Optional.empty(), GrillFight.reply(null, List.of("Q4")));
    assertEquals(Optional.empty(), GrillFight.reply(null, List.of("Q4", "pass")));
  }

  @Test
  void theFightGoesOnOnlyWhenOneNearbyMoveIsClearlyBest() {
    int[] reply = {16, 16};
    int[] answer = {15, 15};
    GrillFight.Position forcing = searched(800, move("Q3", 52, 1), move("K10", 41, -2));
    Optional<GrillPuzzle> next =
        GrillFight.nextMove(forcing, new int[] {15, 16}, reply, answer, 25, false);
    assertTrue(next.isPresent());
    assertEquals("", next.get().gameMove(), "no game move in a fight's later moves");
    assertEquals(11, next.get().gameWinrateLoss(), 1e-9, "the runner-up's loss");
    assertEquals(25, next.get().moveNumber());

    GrillFight.Position calm = searched(800, move("Q3", 52, 1), move("K10", 48, 0));
    assertTrue(GrillFight.nextMove(calm, new int[] {15, 16}, reply, answer, 25, false).isEmpty());
    assertTrue(
        GrillFight.nextMove(forcing, new int[] {3, 3}, reply, answer, 25, false).isEmpty(),
        "the best move is elsewhere: the fight is over");
    GrillFight.Position single = searched(800, move("Q3", 52, 1));
    assertTrue(GrillFight.nextMove(single, new int[] {15, 16}, reply, answer, 25, false).isEmpty());
  }

  @Test
  void whereTheGameIsDecidedPointsSayWhetherAMoveIsForcing() {
    int[] near = {15, 16};
    GrillFight.Position decided = searched(800, move("Q3", 95, 12), move("K10", 94, 7));
    Optional<GrillPuzzle> next =
        GrillFight.nextMove(decided, near, new int[] {16, 16}, new int[] {15, 15}, 25, true);
    assertTrue(next.isPresent(), "1% win rate but 5 points");
    // A good answer there is judged by points, not held back by the tiny win rate gap.
    GrillJudge.Position before =
        new GrillJudge.Position(
            800,
            95,
            12,
            true,
            List.of(
                new GrillJudge.Candidate("Q3", 500, 95, 12),
                new GrillJudge.Candidate("R2", 200, 94.6, 10.5)));
    assertEquals(
        GrillVerdict.GREAT,
        GrillJudge.fromSearchBefore(before, next.get(), "R2").get().verdict(),
        "1.5 points lost is great");
    GrillFight.Position small = searched(800, move("Q3", 95, 12), move("K10", 94, 10));
    assertTrue(
        GrillFight.nextMove(small, near, new int[] {16, 16}, new int[] {15, 15}, 25, true)
            .isEmpty());
  }

  @Test
  void aFightsLaterMoveIsJudgedAgainstTheRunnerUp() {
    GrillPuzzle step = new GrillPuzzle(25, false, "", 11, Double.NaN);
    GrillJudge.Position before =
        new GrillJudge.Position(
            800,
            52,
            1,
            false,
            List.of(
                new GrillJudge.Candidate("Q3", 500, 52, 1),
                new GrillJudge.Candidate("R2", 200, 49.5, 0),
                new GrillJudge.Candidate("K10", 100, 41, 0)));
    assertEquals(
        GrillVerdict.PERFECT, GrillJudge.fromSearchBefore(before, step, "Q3").get().verdict());
    assertEquals(
        GrillVerdict.GREAT, GrillJudge.fromSearchBefore(before, step, "R2").get().verdict());
    assertEquals(
        GrillVerdict.MISS, GrillJudge.fromSearchBefore(before, step, "K10").get().verdict());
    assertEquals(GrillVerdict.MISS, GrillFight.worst(GrillVerdict.GOOD, GrillVerdict.MISS));
    assertEquals(GrillVerdict.GOOD, GrillFight.worst(null, GrillVerdict.GOOD));
  }
}
