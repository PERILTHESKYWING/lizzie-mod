package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GrillVerdictTest {
  private static final double OPEN = 50;

  @Test
  void theWinRateGivenAwayDecidesInAnOpenGame() {
    assertEquals(GrillVerdict.PERFECT, GrillVerdict.of(0.8, Double.NaN, 20, OPEN, false));
    assertEquals(GrillVerdict.GREAT, GrillVerdict.of(2.9, Double.NaN, 20, OPEN, false));
    assertEquals(GrillVerdict.GOOD, GrillVerdict.of(5.5, Double.NaN, 20, OPEN, false));
    assertEquals(GrillVerdict.BETTER, GrillVerdict.of(9, Double.NaN, 20, OPEN, false));
    assertEquals(GrillVerdict.MISS, GrillVerdict.of(15, Double.NaN, 20, OPEN, false));
  }

  @Test
  void theEnginesOwnMoveIsAlwaysPerfect() {
    assertEquals(GrillVerdict.PERFECT, GrillVerdict.of(4, 3, 20, OPEN, true));
  }

  @Test
  void aLossIsRatedByTheRoundedNumberShown() {
    assertEquals(GrillVerdict.PERFECT, GrillVerdict.of(1.04, Double.NaN, 20, OPEN, false));
    assertEquals(GrillVerdict.GREAT, GrillVerdict.of(1.06, Double.NaN, 20, OPEN, false));
  }

  @Test
  void pointsDoNotOverruleTheWinRateWhileTheGameIsOpen() {
    assertEquals(GrillVerdict.GREAT, GrillVerdict.of(2, 4, 20, OPEN, false));
  }

  @Test
  void onceTheGameIsDecidedThePointsCountToo() {
    // At 96% the win rate hardly moves, but giving away 4 points is no great move.
    assertEquals(GrillVerdict.GOOD, GrillVerdict.of(0.5, 4, 20, 96, false));
    assertEquals(GrillVerdict.BETTER, GrillVerdict.of(0.5, 8, 20, 4, false));
    assertEquals(GrillVerdict.PERFECT, GrillVerdict.of(0.5, 0.6, 20, 96, false));
  }

  @Test
  void aSolveMustClearlyBeatTheGameMove() {
    // The game's move lost 7%: losing 5.5% is a small step, not a solution.
    assertEquals(GrillVerdict.MISS, GrillVerdict.of(5.5, Double.NaN, 7, OPEN, false));
    assertEquals(GrillVerdict.GOOD, GrillVerdict.of(5, Double.NaN, 7, OPEN, false));
    // As good as the engine's move always solves it, however small the game's loss.
    assertEquals(GrillVerdict.PERFECT, GrillVerdict.of(0.9, Double.NaN, 1.5, OPEN, false));
  }

  @Test
  void betterWinsBackAtLeastFortyPercentOfTheLoss() {
    assertEquals(GrillVerdict.BETTER, GrillVerdict.of(18, Double.NaN, 30, OPEN, false));
    assertEquals(GrillVerdict.MISS, GrillVerdict.of(18.5, Double.NaN, 30, OPEN, false));
  }

  @Test
  void onlyTheTopThreeRatingsSolveAPuzzle() {
    assertTrue(GrillVerdict.PERFECT.solved());
    assertTrue(GrillVerdict.GREAT.solved());
    assertTrue(GrillVerdict.GOOD.solved());
    assertFalse(GrillVerdict.BETTER.solved());
    assertFalse(GrillVerdict.MISS.solved());
  }
}
