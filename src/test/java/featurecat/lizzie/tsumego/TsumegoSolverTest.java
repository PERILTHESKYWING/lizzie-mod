package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class TsumegoSolverTest {
  private static final byte B = TsumegoPosition.BLACK;
  private static final byte W = TsumegoPosition.WHITE;

  private static TsumegoSolver solver() {
    return new TsumegoSolver(2_000_000, 16);
  }

  /** White's straight three on the top edge: the middle point decides. */
  private static TsumegoPosition straightThree() {
    return TsumegoPosition.parse(B, "...OX#", "OOOOX#", "XXXXX#", "######");
  }

  @Test
  void vitalPointKillsStraightThree() {
    TsumegoSolution s = solver().solve(straightThree(), B);
    assertEquals(TsumegoOutcome.Kind.CLEAN_KILL, s.best().kind());
    assertTrue(s.unique(), "only the middle point kills");
    assertArrayEquals(new int[] {1, 0}, s.correctMoves().get(0));
  }

  @Test
  void vitalPointMakesLifeForTheDefender() {
    TsumegoSolution s = solver().solve(straightThree(), W);
    assertEquals(TsumegoOutcome.Kind.CLEAN_LIFE, s.best().kind());
    assertTrue(s.unique());
    assertArrayEquals(new int[] {1, 0}, s.correctMoves().get(0));
  }

  /**
   * White has one eye in the corner and a ko for the second: Black takes the ko at 2-0 and wins it
   * when it has at least as many threats as White.
   */
  private static TsumegoPosition directKo() {
    return TsumegoPosition.parse(B, ".O.OX#", "OOOXX#", "XXXXX#", "######");
  }

  @Test
  void directKoNeedsAsManyThreatsAsTheDefender() {
    TsumegoSolution s = solver().solve(directKo(), B);
    assertEquals(TsumegoOutcome.Kind.KO, s.best().kind());
    assertEquals(0, s.best().killThreats());
    assertTrue(s.unique());
    assertArrayEquals(new int[] {2, 0}, s.correctMoves().get(0));
  }

  @Test
  void koIsNeverScoredLikeACleanKill() {
    TsumegoOutcome clean = solver().evaluate(straightThree(), B);
    TsumegoOutcome ko = solver().evaluate(directKo(), B);
    assertTrue(clean.compareForAttacker(ko) < 0, clean + " should beat " + ko);
  }

  /**
   * The same ko right after Black took it. Black to play just connects; White to play retakes
   * first, so Black then needs one ko threat more than White. Every tempo the attacker is behind in
   * a ko (an approach move, 缓气) costs one threat the same way.
   */
  @Test
  void koTheDefenderTakesFirstNeedsOneThreatMore() {
    TsumegoPosition afterTake = TsumegoPosition.parse(B, ".OX.X#", "OOOXX#", "XXXXX#", "######");
    assertEquals(TsumegoOutcome.Kind.CLEAN_KILL, solver().evaluate(afterTake, B).kind());
    TsumegoOutcome whiteFirst = solver().evaluate(afterTake, W);
    assertEquals(TsumegoOutcome.Kind.KO, whiteFirst.kind());
    assertEquals(1, whiteFirst.killThreats());
    TsumegoOutcome blackFirst = solver().evaluate(directKo(), B);
    assertTrue(
        blackFirst.compareForAttacker(whiteFirst) < 0, blackFirst + " should beat " + whiteFirst);
  }

  /**
   * Black's 2-0 stone is cut off from the wall. Filling 3-0 looks like filling Black's own eye (all
   * neighbours are black, the wall or the edge) but it connects the stone to the wall, and then
   * White has no room for two eyes. Skipping it as an eye made White look alive.
   */
  @Test
  void connectingToTheWallIsNotSkippedAsAnEye() {
    TsumegoPosition p = TsumegoPosition.parse(B, ".OX.#", "OO.X#", "...X#", "#####");
    assertEquals(TsumegoOutcome.Kind.CLEAN_KILL, solver().evaluate(p, W).kind());
  }

  /**
   * After White 1-1 captures, the black stone at 0-1 and the one at 1-2 (alive on the wall) meet
   * only through 0-2, which looked like Black's own eye. Black must be able to fill it.
   */
  @Test
  void connectingTwoOwnBlocksIsNotSkippedAsAnEye() {
    TsumegoPosition p = TsumegoPosition.parse(B, ".OXO#", "..XO#", "..OO#", "#####");
    assertEquals(TsumegoOutcome.Kind.CLEAN_KILL, solver().evaluate(p, W).kind());
  }

  /**
   * Two black stones inside a straight four share White's only liberties. Black filling one lets
   * White capture three stones and the straight three left behind dies at its vital point.
   */
  @Test
  void sacrificeIntoStraightThreeKills() {
    TsumegoPosition p = TsumegoPosition.parse(B, ".XX.OX#", "OOOOOX#", "XXXXXX#", "#######");
    TsumegoSolution s = solver().solve(p, B);
    assertEquals(TsumegoOutcome.Kind.CLEAN_KILL, s.best().kind());
    assertEquals(2, s.correctMoves().size(), "either end works");
  }

  /**
   * Three black stones inside a straight five share White's only two liberties: filling one gives
   * White a straight four, so neither side can play there. Seki.
   */
  private static TsumegoPosition seki() {
    return TsumegoPosition.parse(B, ".XXX.OX#", "OOOOOOX#", "XXXXXXX#", "########");
  }

  @Test
  void sekiIsNeitherKillNorLife() {
    assertEquals(TsumegoOutcome.Kind.SEKI, solver().evaluate(seki(), B).kind());
    assertEquals(TsumegoOutcome.Kind.SEKI, solver().evaluate(seki(), W).kind());
  }

  @Test
  void sekiHasNoCorrectStoneForEitherSide() {
    TsumegoSolution s = solver().solve(seki(), B);
    assertEquals(List.of(), s.correctMoves());
    assertEquals(2, s.wrongMoves().size());
  }

  @Test
  void mainLineStartsWithTheCorrectMove() {
    TsumegoSolution s = solver().solve(straightThree(), B);
    assertArrayEquals(new int[] {1, 0, 0}, s.mainLine().get(0));
  }
}
