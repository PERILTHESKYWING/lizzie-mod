package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class GrillBoardMarksTest {
  @Test
  void itRemembersWhereTheGridWasPaintedEvenWithNothingMarked() {
    GrillBoardMarks marks = new GrillBoardMarks();
    assertNull(marks.grid(), "unknown before the board is painted");
    Graphics2D g = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).createGraphics();
    try {
      marks.paint(g, 40, 52, 36, 36);
      assertArrayEquals(new int[] {40, 52, 36}, marks.grid());
      marks.paint(g, 40, 52, 0, 0);
      assertArrayEquals(new int[] {40, 52, 36}, marks.grid(), "a board not laid out yet");
    } finally {
      g.dispose();
    }
  }

  @Test
  void aStoneThatWasTakenHasNoNumberAndAKoPointOnlyItsLast() {
    int[] taken = {2, 2};
    int[] ko = {5, 5};
    int[] other = {8, 8};
    GrillBoardMarks marks = new GrillBoardMarks();
    marks.showSequence(
        List.of(ko, taken, other, ko), true, point -> point[0] != 2); // 1 and 4 in the ko
    BufferedImage board = painted(marks);
    assertFalse(marked(board, taken), "no number on an empty point");
    assertTrue(marked(board, other));
    assertEquals(4, marks.sequence().size());

    marks.showSequence(List.of(new int[] {0, 0}, taken, other, ko), true, point -> point[0] == 5);
    assertArrayEquals(
        pixels(painted(marks), ko), pixels(board, ko), "only the 4, not a 1 under it");
  }

  private static BufferedImage painted(GrillBoardMarks marks) {
    BufferedImage image = new BufferedImage(400, 400, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    marks.paint(g, 20, 20, 36, 36);
    g.dispose();
    return image;
  }

  private static int[] pixels(BufferedImage image, int[] point) {
    return image.getRGB(20 + point[0] * 36 - 18, 20 + point[1] * 36 - 18, 36, 36, null, 0, 36);
  }

  private static boolean marked(BufferedImage image, int[] point) {
    return Arrays.stream(pixels(image, point)).anyMatch(rgb -> rgb != 0);
  }
}
