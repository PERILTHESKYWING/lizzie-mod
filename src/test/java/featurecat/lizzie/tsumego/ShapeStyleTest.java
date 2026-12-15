package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ShapeStyleTest {
  private static final int SIZE = 19;

  private static byte[] board(String... rows) {
    byte[] stones = new byte[SIZE * SIZE];
    for (int y = 0; y < rows.length; y++) {
      for (int x = 0; x < rows[y].length(); x++) {
        char c = rows[y].charAt(x);
        stones[y * SIZE + x] =
            c == 'X'
                ? TsumegoPosition.BLACK
                : c == 'O' ? TsumegoPosition.WHITE : TsumegoPosition.EMPTY;
      }
    }
    return stones;
  }

  private static byte[] swapColours(byte[] stones) {
    byte[] out = stones.clone();
    for (int i = 0; i < out.length; i++) {
      out[i] = out[i] == TsumegoPosition.EMPTY ? out[i] : (byte) (3 - out[i]);
    }
    return out;
  }

  private static final String[] SHAPE = {"....O.OX", "....OOOX", ".OO.XXXX", "XXXXX..."};

  @Test
  void scoresMatchTheTrainingScript() {
    // Reference values from the script that wrote the table (same keys, same box, same mean).
    ShapeStyle style = ShapeStyle.standard();
    assertEquals(-0.638667, style.score(board(SHAPE), SIZE), 1e-4);
    assertEquals(-1.11, style.score(board(".X.OX", "XXOOX", "OO.XX", ".OXX."), SIZE), 1e-4);
    assertEquals(0, style.score(new byte[SIZE * SIZE], SIZE));
  }

  @Test
  void colourAndBoardSymmetriesScoreTheSame() {
    ShapeStyle style = ShapeStyle.standard();
    byte[] stones = board(SHAPE);
    double s = style.score(stones, SIZE);
    assertEquals(s, style.score(swapColours(stones), SIZE), 1e-9);
    assertEquals(s, style.score(CornerSeed.transpose(stones), SIZE), 1e-9);
    assertEquals(s, style.score(CornerSeed.mirror(stones), SIZE), 1e-9);
  }

  @Test
  void keysFoldSymmetriesAndColours() {
    byte[] a = board("X.", "O.");
    byte[] b = board("O.", "X.");
    byte[] c = board("XO");
    // Corner point, first line (line 0); the three neighbourhoods are the same up to symmetry.
    assertEquals(ShapeStyle.key(a, SIZE, 0, 0), ShapeStyle.key(b, SIZE, 0, 0));
    assertEquals(ShapeStyle.key(a, SIZE, 0, 0), ShapeStyle.key(c, SIZE, 0, 0));
    assertEquals("####O.#X.0", ShapeStyle.key(a, SIZE, 0, 0));
  }

  @Test
  void unseenKeysTakeTheDefaultWeight() {
    // One stone in the corner: its box plus one line is 2x2 = 4 points, one of them a known key.
    byte[] stones = board("X");
    String corner = ShapeStyle.key(stones, SIZE, 0, 0);
    ShapeStyle style = ShapeStyle.parse(List.of("default -0.5", corner + " 1.5"));
    assertEquals((1.5 - 3 * 0.5) / 4, style.score(stones, SIZE), 1e-9);
  }
}
