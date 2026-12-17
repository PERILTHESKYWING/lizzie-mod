package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KoCaptureTest {
  private static final int N = TrapHunt.SIZE;
  private static final byte B = TsumegoPosition.BLACK;
  private static final byte W = TsumegoPosition.WHITE;

  /** Rows from the top-left corner: X Black, O White, anything else empty. */
  private static byte[] board(String... rows) {
    byte[] s = new byte[N * N];
    for (int y = 0; y < rows.length; y++) {
      for (int x = 0; x < rows[y].length(); x++) {
        char c = rows[y].charAt(x);
        s[y * N + x] = c == 'X' ? B : c == 'O' ? W : TsumegoPosition.EMPTY;
      }
    }
    return s;
  }

  private static int at(int x, int y) {
    return y * N + x;
  }

  @Test
  void takingTheStoneOfAKoIsAKoCapture() {
    byte[] b = board(".O.OX", "OOOXX", "XXXXX");
    assertTrue(KoCapture.play(b, at(2, 0), B));
    assertTrue(b[at(3, 0)] == TsumegoPosition.EMPTY, "the white stone is taken");
  }

  @Test
  void aCaptureThatCannotBeTakenBackAtOnceIsNoKo() {
    // The black stone keeps a second liberty after taking.
    assertFalse(KoCapture.play(board(".O..X", "OOOXX", "XXXXX"), at(2, 0), B));
    // Two stones taken: a recapture would not repeat the position.
    assertFalse(KoCapture.play(board(".O.OOX", "OOOXXX", "XXXXXX"), at(2, 0), B));
    // Joined to its own stones after taking.
    assertFalse(KoCapture.play(board(".OXO.X", "OOOXXX", "XXXXXX"), at(4, 0), B));
    // No capture at all.
    assertFalse(KoCapture.play(board("....X", "OOOXX"), at(1, 0), B));
  }

  @Test
  void aLineIsAKoWhenEitherSideTakesAKoInIt() {
    byte[] b = board(".O.OX", "OOOXX", "XXXXX");
    assertTrue(KoCapture.inLine(b, B, new int[] {at(2, 0)}));
    // White passes, then Black takes: still the same ko.
    assertTrue(KoCapture.inLine(b, W, new int[] {KataGoJudge.PASS, at(2, 0)}));
    // White fills its own eye first: Black then takes the whole group, no ko.
    assertFalse(KoCapture.inLine(b, W, new int[] {at(2, 0), at(0, 0)}));
    assertTrue(b[at(3, 0)] == W, "the line is played on a copy");
  }
}
