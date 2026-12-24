package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class ThemePreviewGridTest {
  private static final int BLACK = Color.BLACK.getRGB();

  private static BufferedImage paint(int width, int height, int columns, int rows) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    g.setColor(Color.BLACK);
    ThemePreviewGrid.paint(g, 60, 60, 30, columns, rows, width, height);
    g.dispose();
    return image;
  }

  @Test
  void theLinesRunToTheEdgesOfAWidePreview() {
    BufferedImage wide = paint(470, 180, 19, 19);
    assertEquals(BLACK, wide.getRGB(469, 60), "the lines across reach the right edge");
    assertEquals(BLACK, wide.getRGB(450, 179), "the lines down reach the bottom edge");
  }

  @Test
  void aSmallBoardEndsAtItsLastLines() {
    BufferedImage small = paint(470, 400, 5, 7);
    assertEquals(BLACK, small.getRGB(60 + 4 * 30, 60 + 6 * 30));
    assertEquals(0, small.getRGB(60 + 4 * 30 + 5, 60));
    assertEquals(0, small.getRGB(60, 60 + 6 * 30 + 5));
  }
}
