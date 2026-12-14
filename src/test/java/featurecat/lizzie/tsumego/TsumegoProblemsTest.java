package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TsumegoProblemsTest {
  private static final byte B = TsumegoPosition.BLACK;
  private static final byte W = TsumegoPosition.WHITE;

  /** A 9x9 board with White's straight three in the top-left corner and Black around it. */
  private static byte[] cornerRows() {
    String[] rows = {
      "...OX....",
      "OOOOX....",
      "XXXXX....",
      ".........",
      ".........",
      ".........",
      ".........",
      ".........",
      "........."
    };
    byte[] out = new byte[81];
    for (int y = 0; y < 9; y++) {
      for (int x = 0; x < 9; x++) {
        char c = rows[y].charAt(x);
        out[y * 9 + x] = c == 'X' ? B : c == 'O' ? W : TsumegoPosition.EMPTY;
      }
    }
    return out;
  }

  private static byte[] toColumns(byte[] rows) {
    byte[] cols = new byte[81];
    for (int y = 0; y < 9; y++) {
      for (int x = 0; x < 9; x++) {
        cols[x * 9 + y] = rows[y * 9 + x];
      }
    }
    return cols;
  }

  @Test
  void theSurroundingColourAttacks() {
    assertEquals(B, TsumegoProblems.detectAttacker(9, 9, cornerRows()));
  }

  @Test
  void readsLizzieColumnOrderAndBuildsATightRegion() {
    TsumegoPosition p = TsumegoProblems.fromColumns(9, 9, toColumns(cornerRows()), (byte) 0);
    assertEquals(W, p.stoneAt(3, 0));
    assertEquals(B, p.stoneAt(4, 1));
    assertTrue(p.inRegion(0, 0));
    assertTrue(p.inRegion(4, 2));
    // Black closes the box on the right and below, so nothing beyond it is searched.
    assertFalse(p.inRegion(5, 0));
    assertFalse(p.inRegion(0, 3));
    assertEquals(3, p.emptyPoints());
    TsumegoSolution s = new TsumegoSolver(1_000_000, 16).solve(p, B);
    assertEquals(TsumegoOutcome.Kind.CLEAN_KILL, s.best().kind());
  }

  @Test
  void aChosenAttackerWins() {
    TsumegoPosition p = TsumegoProblems.fromColumns(9, 9, toColumns(cornerRows()), W);
    assertEquals(W, p.attacker());
  }

  @Test
  void needsBothColours() {
    byte[] rows = new byte[81];
    rows[0] = B;
    assertNull(TsumegoProblems.fromColumns(9, 9, rows, (byte) 0));
  }
}
