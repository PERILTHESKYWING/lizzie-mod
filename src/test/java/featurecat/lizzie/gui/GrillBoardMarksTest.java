package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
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
}
