package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TsumegoCreatorTest {
  private static final byte B = TsumegoPosition.BLACK;
  private static final byte W = TsumegoPosition.WHITE;

  /** A 19x19 board with {@code rows} in the top-left corner (X black, O white). */
  private static byte[] board(String... rows) {
    byte[] stones = new byte[19 * 19];
    for (int y = 0; y < rows.length; y++) {
      for (int x = 0; x < rows[y].length(); x++) {
        char c = rows[y].charAt(x);
        stones[y * 19 + x] = c == 'X' ? B : c == 'O' ? W : TsumegoPosition.EMPTY;
      }
    }
    return stones;
  }

  /** Black to kill: the placement at d2 is the only answer. */
  private static final String[] PLACEMENT =
      new String[] {"....O.OX", "....OOOX", ".OO.XXXX", "XXXXX..."};

  private static TsumegoCreator creator() {
    return new TsumegoCreator(1, TsumegoCreator.NODES_PER_SEARCH, () -> false);
  }

  @Test
  void checkWalksTheUniqueMainLineOfAKnownProblem() {
    TsumegoCreator.Check c =
        creator().check(board(PLACEMENT), B, TsumegoCreator.Goal.KILL, new int[] {3, 1});
    assertNotNull(c);
    assertEquals(TsumegoOutcome.Kind.CLEAN_KILL, c.solution.best().kind());
    assertEquals(0, c.defects(), "the answer and every main-line answer are unique");
    assertEquals(3, c.line.get(0)[0]);
    assertEquals(1, c.line.get(0)[1]);
    assertTrue(c.blackMoves() >= 3, "main line " + c.line.size());
  }

  @Test
  void checkRejectsAWrongTargetAndTheWrongGoal() {
    TsumegoCreator creator = creator();
    // b2 is not an answer.
    assertNull(creator.check(board(PLACEMENT), B, TsumegoCreator.Goal.KILL, new int[] {1, 1}));
    // With Black as the defender the colours do not make a "Black to live" problem.
    assertNull(creator.check(board(PLACEMENT), W, TsumegoCreator.Goal.LIVE, null));
  }

  @Test
  void checkRejectsAProblemThatIsAlreadyDecided() {
    // White is dead even if White plays first: no problem to solve.
    byte[] dead = board("..OOX", "OOOOX", "XXXXX");
    assertNull(creator().check(dead, B, TsumegoCreator.Goal.KILL, null));
  }

  @Test
  void goalsAcceptOnlyTheirOwnResults() {
    TsumegoOutcome cleanKill =
        new TsumegoOutcome(TsumegoOutcome.ALWAYS, TsumegoOutcome.ALWAYS, true);
    TsumegoOutcome directKo = new TsumegoOutcome(0, 0, true);
    TsumegoOutcome approachKo = new TsumegoOutcome(2, 2, true);
    TsumegoOutcome seki = new TsumegoOutcome(TsumegoOutcome.NEVER, TsumegoOutcome.ALWAYS, true);
    TsumegoOutcome life = new TsumegoOutcome(TsumegoOutcome.NEVER, TsumegoOutcome.NEVER, true);
    assertTrue(TsumegoCreator.fits(TsumegoCreator.Goal.KILL, cleanKill));
    assertTrue(TsumegoCreator.fits(TsumegoCreator.Goal.KILL, directKo));
    assertFalse(TsumegoCreator.fits(TsumegoCreator.Goal.KILL, approachKo), "Black must win it");
    assertFalse(TsumegoCreator.fits(TsumegoCreator.Goal.KILL, seki));
    assertTrue(TsumegoCreator.fits(TsumegoCreator.Goal.LIVE, seki));
    assertTrue(TsumegoCreator.fits(TsumegoCreator.Goal.LIVE, life));
    assertTrue(TsumegoCreator.fits(TsumegoCreator.Goal.LIVE, directKo));
    assertFalse(TsumegoCreator.fits(TsumegoCreator.Goal.LIVE, cleanKill));
    assertFalse(TsumegoCreator.fits(TsumegoCreator.Goal.KILL, TsumegoOutcome.unknown()));
  }

  @Test
  void sealedNeedsTheDefenderShutIn() {
    assertTrue(TsumegoCreator.sealed(board(PLACEMENT), W));
    // An open path along the first line leads out of the attacker's box.
    assertFalse(TsumegoCreator.sealed(board("....O.O.", "....OOOX", ".OO.XXXX", "XXXXX..."), W));
  }

  @Test
  void shapeRulesRejectScatteredStones() {
    assertTrue(TsumegoCreator.looksLikeAProblem(board(PLACEMENT), B));
    // Three separate white groups.
    assertFalse(TsumegoCreator.looksLikeAProblem(board("O.O.O.X", "XX.XXXX", "......."), B));
    // A stone far from any stone of the other colour.
    byte[] stray = board(PLACEMENT);
    stray[6 * 19 + 10] = B;
    assertFalse(TsumegoCreator.looksLikeAProblem(stray, B));
  }

  @Test
  void theRegionStopsOneStepOutsideTheWall() {
    TsumegoPosition p = TsumegoPosition.enclosed(19, 19, board(PLACEMENT), B);
    assertTrue(p.inRegion(0, 0), "the defender's room");
    assertTrue(p.inRegion(7, 0), "a wall stone touching the room");
    assertTrue(p.inRegion(8, 0), "that wall stone's outside liberty");
    assertFalse(p.inRegion(9, 0), "further out is wall");
    assertTrue(p.inRegion(0, 4), "the outside liberty of the wall below");
    assertFalse(p.inRegion(0, 5), "further out below");
    assertFalse(p.inRegion(5, 4), "a wall stone that does not touch the room is wall");
    assertTrue(p.isTarget(4, 0));
  }

  @Test
  void seedsAreLegalCornerShapes() {
    Random random = new Random(3);
    int made = 0;
    for (int i = 0; i < 200; i++) {
      byte[] s = CornerSeed.next(random, i % 2 == 0 ? B : W);
      if (s == null) {
        continue;
      }
      made++;
      assertTrue(CornerSeed.acceptable(s, i % 2 == 0 ? W : B));
      for (int y = 0; y < 19; y++) {
        for (int x = 0; x < 19; x++) {
          if (s[y * 19 + x] != TsumegoPosition.EMPTY) {
            assertTrue(x <= CornerSeed.MAX_BOX && y <= CornerSeed.MAX_BOX, "within a quarter");
          }
        }
      }
    }
    assertTrue(made > 100, "most seeds are usable: " + made);
  }

  /**
   * End to end on a sketched shape: the problem made from it is re-solved from scratch and must
   * have exactly the one first move the creator says, reach the goal, have a legal main line, and
   * every wrong line must start with a wrong move.
   */
  @Test
  void problemFromASketchIsProvenAndUnique() {
    CreatedProblem p = creator().fromSeed(board(PLACEMENT), TsumegoCreator.Goal.KILL);
    assertNotNull(p);
    assertEquals(TsumegoCreator.Goal.KILL, p.goal());
    byte[] stones = new byte[19 * 19];
    for (int y = 0; y < 19; y++) {
      for (int x = 0; x < 19; x++) {
        stones[y * 19 + x] = p.stoneAt(x, y);
      }
    }
    TsumegoPosition position = TsumegoPosition.enclosed(19, 19, stones, p.attacker());
    TsumegoSolution s = new TsumegoSolver(2_000_000, 18).solve(position, B);
    assertTrue(s.complete());
    assertTrue(TsumegoCreator.fits(p.goal(), s.best()), s.best().toString());
    assertEquals(1, s.correctMoves().size());
    int[] first = p.solution().moves().get(0);
    assertEquals(first[0], s.correctMoves().get(0)[0]);
    assertEquals(first[1], s.correctMoves().get(0)[1]);
    assertTrue(p.solution().moves().size() >= 2 * TsumegoCreator.MIN_BLACK_MOVES - 1);
    assertFalse(p.wrongMoves().isEmpty());
    for (CreatedProblem.Variation v : p.wrongMoves()) {
      assertTrue(TsumegoCreator.indexOf(s.wrongMoves(), v.moves().get(0)) >= 0);
    }
    List<int[]> line = p.solution().moves();
    TsumegoPosition q = position;
    for (int i = 0; i < line.size(); i++) {
      q = q.play(line.get(i)[0], line.get(i)[1], i % 2 == 0 ? B : W);
      assertNotNull(q, "main-line move " + (i + 1) + " is legal");
    }
  }

  @Test
  void cancellingStopsTheCreator() {
    assertNull(new TsumegoCreator(1, TsumegoCreator.NODES_PER_SEARCH, () -> true).create());
  }
}
