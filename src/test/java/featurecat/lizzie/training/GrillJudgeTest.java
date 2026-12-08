package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class GrillJudgeTest {
  private static final GrillPuzzle PUZZLE = new GrillPuzzle(87, true, "D4", 24, 8.5);

  private static GrillJudge.Position before() {
    return new GrillJudge.Position(
        1000,
        62,
        3.0,
        true,
        List.of(
            new GrillJudge.Candidate("Q16", 600, 62, 3.0),
            new GrillJudge.Candidate("R14", 250, 60.5, 2.4),
            new GrillJudge.Candidate("C3", 40, 55, 0.5)));
  }

  @Test
  void theEnginesMoveIsPerfectAtOnce() {
    GrillGrade grade = GrillJudge.fromSearchBefore(before(), PUZZLE, "q16").orElseThrow();
    assertEquals(GrillVerdict.PERFECT, grade.verdict());
    assertTrue(grade.playedBest());
    assertEquals(0, grade.winrateLoss());
    assertEquals("Q16", grade.bestMove());
  }

  @Test
  void aWellSearchedCandidateIsJudgedFromTheSameSearch() {
    GrillGrade grade = GrillJudge.fromSearchBefore(before(), PUZZLE, "R14").orElseThrow();
    assertEquals(1.5, grade.winrateLoss(), 1e-9);
    assertEquals(0.6, grade.scoreLoss(), 1e-9);
    assertEquals(GrillVerdict.GREAT, grade.verdict());
    assertEquals(250, grade.visits());
  }

  @Test
  void aDecidedGameIsRatedAndShownInPoints() {
    GrillJudge.Position won =
        new GrillJudge.Position(
            1000,
            95,
            12.0,
            true,
            List.of(
                new GrillJudge.Candidate("Q16", 600, 95, 12.0),
                new GrillJudge.Candidate("R14", 300, 94.6, 7.0)));
    GrillGrade grade = GrillJudge.fromSearchBefore(won, PUZZLE, "R14").orElseThrow();
    assertTrue(grade.byPoints());
    assertEquals(5.0, grade.scoreLoss(), 1e-9);
    assertFalse(
        GrillJudge.fromSearchBefore(before(), PUZZLE, "R14").orElseThrow().byPoints(),
        "a close game is shown in win rate");
  }

  @Test
  void aThinlySearchedMoveNeedsTheSearchAfterIt() {
    assertFalse(GrillJudge.judgedBySearchBefore(before(), PUZZLE, "C3"), "40 visits is noise");
    assertFalse(GrillJudge.judgedBySearchBefore(before(), PUZZLE, "K10"), "not searched");
  }

  @Test
  void theGameMoveScoresWhatItLostInTheGame() {
    GrillGrade grade = GrillJudge.fromSearchBefore(before(), PUZZLE, "D4").orElseThrow();
    assertTrue(grade.gameMove());
    assertEquals(GrillVerdict.MISS, grade.verdict());
    assertEquals(24, grade.winrateLoss());
    assertEquals(8.5, grade.scoreLoss());
  }

  @Test
  void theSearchAfterIsSeenFromThePlayersSide() {
    // After K10 White has 41%, so Black has 59%: 3 below the best move's 62%.
    GrillJudge.Position after = new GrillJudge.Position(400, 41, -1.0, true, List.of());
    GrillGrade grade = GrillJudge.fromSearchAfter(before(), PUZZLE, "K10", after);
    assertEquals(3.0, grade.winrateLoss(), 1e-9);
    assertEquals(2.0, grade.scoreLoss(), 1e-9);
    assertEquals(GrillVerdict.GREAT, grade.verdict());
    assertEquals(400, grade.visits());
  }

  @Test
  void aMoveBetterThanTheBestScoresNoLoss() {
    GrillJudge.Position after = new GrillJudge.Position(400, 30, -6.0, true, List.of());
    GrillGrade grade = GrillJudge.fromSearchAfter(before(), PUZZLE, "K10", after);
    assertEquals(0, grade.winrateLoss());
    assertEquals(0, grade.scoreLoss());
    assertEquals(GrillVerdict.PERFECT, grade.verdict());
  }

  @Test
  void withoutAScoreOnlyTheWinRateCounts() {
    GrillJudge.Position before =
        new GrillJudge.Position(
            800, 55, 0, false, List.of(new GrillJudge.Candidate("Q16", 700, 55, 0)));
    GrillJudge.Position after = new GrillJudge.Position(300, 52, 0, false, List.of());
    GrillGrade grade = GrillJudge.fromSearchAfter(before, PUZZLE, "K10", after);
    assertFalse(grade.hasScore());
    assertEquals(7.0, grade.winrateLoss(), 1e-9);
    assertEquals(GrillVerdict.BETTER, grade.verdict());
  }
}
