package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.tsumego.TsumegoPosition;
import featurecat.lizzie.tsumego.TsumegoProblems;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

class TsumegoSolveDialogTest {
  private final ResourceBundle bundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);

  /** A 19x19 board in Lizzie's column order with the given stones, as {x, y, colour}. */
  private static TsumegoPosition board(int[]... stones) {
    byte[] columns = new byte[19 * 19];
    for (int[] s : stones) {
      columns[s[0] * 19 + s[1]] = (byte) s[2];
    }
    return TsumegoProblems.fromColumns(19, 19, columns, TsumegoPosition.EMPTY);
  }

  @Test
  void aWholeGameIsRefusedAtOnce() {
    TsumegoPosition opening =
        board(new int[] {3, 3, 1}, new int[] {15, 15, 2}, new int[] {15, 3, 1});
    String refusal = TsumegoSolveDialog.refusal(bundle, opening);
    assertTrue(refusal.startsWith(TsumegoProblems.emptyPoints(opening) + " empty points"), refusal);
  }

  @Test
  void aCornerProblemIsWorthTrying() {
    TsumegoPosition corner =
        board(
            new int[] {0, 1, 2},
            new int[] {1, 1, 2},
            new int[] {2, 1, 2},
            new int[] {2, 0, 2},
            new int[] {3, 0, 1},
            new int[] {3, 1, 1},
            new int[] {0, 2, 1},
            new int[] {1, 2, 1},
            new int[] {2, 2, 1});
    assertEquals(2 + 1, TsumegoProblems.emptyPoints(corner));
    assertNull(TsumegoSolveDialog.refusal(bundle, corner));
  }

  @Test
  void aBoardWithoutAProblemSaysSo() {
    assertEquals(
        bundle.getString("TsumegoSolve.noStones"), TsumegoSolveDialog.refusal(bundle, board()));
  }
}
