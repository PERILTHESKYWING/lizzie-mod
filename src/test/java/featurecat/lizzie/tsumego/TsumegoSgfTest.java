package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class TsumegoSgfTest {
  private static final byte B = TsumegoPosition.BLACK;
  private static final byte W = TsumegoPosition.WHITE;

  private static CreatedProblem problem() {
    byte[] stones = new byte[19 * 19];
    stones[1] = W; // b1 in SGF: (1, 0)
    stones[19] = W; // (0, 1)
    stones[2] = B; // (2, 0)
    stones[20] = B; // (1, 1)
    TsumegoOutcome kill = new TsumegoOutcome(TsumegoOutcome.ALWAYS, TsumegoOutcome.ALWAYS, true);
    TsumegoOutcome lives = new TsumegoOutcome(TsumegoOutcome.NEVER, TsumegoOutcome.NEVER, true);
    return CreatedProblem.of(
        stones,
        B,
        TsumegoCreator.Goal.KILL,
        kill,
        new CreatedProblem.Variation(Arrays.asList(new int[] {0, 0}, new int[] {3, 0}), kill),
        Collections.singletonList(
            new CreatedProblem.Variation(Collections.singletonList(new int[] {0, 2}), lives)),
        Collections.emptyList());
  }

  private static final TsumegoSgf.Wording WORDS =
      new TsumegoSgf.Wording() {
        @Override
        public String task(CreatedProblem p) {
          return "Black to kill";
        }

        @Override
        public String correct(CreatedProblem p) {
          return "Correct [dead]";
        }

        @Override
        public String wrong(CreatedProblem p, CreatedProblem.Variation v) {
          return "Wrong: " + v.result().kind();
        }
      };

  @Test
  void writesSetupMainLineAndWrongMoves() {
    String sgf = TsumegoSgf.write(problem(), WORDS, "Test");
    assertEquals(
        "(;GM[1]FF[4]CA[UTF-8]AP[Test]SZ[19]KM[0]PL[B]C[Black to kill]AB[ca][bb]AW[ba][ab]\n"
            + "(;B[aa];W[da]C[Correct [dead\\]])\n"
            + "(;B[ac]C[Wrong: CLEAN_LIFE])\n"
            + ")\n",
        sgf);
  }

  @Test
  void turningMovesStonesAndLinesTogether() {
    CreatedProblem p = problem();
    for (int symmetry = 0; symmetry < 8; symmetry++) {
      CreatedProblem t = p.turned(symmetry);
      int[] first = t.solution().moves().get(0);
      // The corner point stays a corner point and the stones keep their colours and count.
      assertEquals(0, first[0] % 18);
      assertEquals(0, first[1] % 18);
      int black = 0;
      int white = 0;
      for (int y = 0; y < 19; y++) {
        for (int x = 0; x < 19; x++) {
          black += t.stoneAt(x, y) == B ? 1 : 0;
          white += t.stoneAt(x, y) == W ? 1 : 0;
        }
      }
      assertEquals(2, black);
      assertEquals(2, white);
    }
    CreatedProblem mirrored = p.turned(1);
    assertEquals(W, mirrored.stoneAt(18, 1));
    assertEquals(18, mirrored.solution().moves().get(0)[0]);
    CreatedProblem swapped = p.turned(4);
    assertEquals(W, swapped.stoneAt(1, 0));
    assertEquals(W, swapped.stoneAt(0, 1));
    assertEquals(B, swapped.stoneAt(0, 2));
    assertEquals(2, swapped.wrongMoves().get(0).moves().get(0)[0]);
  }
}
