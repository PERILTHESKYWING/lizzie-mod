package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class MoveBlockTest {
  private static BufferedImage board() {
    BufferedImage image = new BufferedImage(120, 100, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    g.setColor(new Color(214, 170, 96));
    g.fillRect(0, 0, 120, 100);
    g.setColor(Color.DARK_GRAY);
    for (int i = 0; i < 120; i += 9) g.drawLine(i, 0, i, 99);
    g.dispose();
    return image;
  }

  @Test
  void paintsTheSamePixelsAsTheBoardSizedOverlayItReplaces() {
    for (boolean black : new boolean[] {true, false}) {
      BufferedImage expected = board();
      BufferedImage overlay = new BufferedImage(90, 70, BufferedImage.TYPE_INT_ARGB);
      Graphics2D o = overlay.createGraphics();
      o.setColor(black ? Color.BLACK : Color.WHITE);
      o.fillRect(40 - 7, 30 - 7, 14, 14);
      o.dispose();
      Graphics2D e = expected.createGraphics();
      e.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      e.drawImage(overlay, 11, 13, null);
      e.dispose();

      BufferedImage actual = board();
      Graphics2D a = actual.createGraphics();
      a.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      a.setColor(Color.RED);
      MoveBlock.paint(MoveBlock.centredOn(40, 30, 7, 14, black), a, 11, 13);
      assertEquals(Color.RED, a.getColor());
      a.dispose();

      for (int y = 0; y < 100; y++)
        for (int x = 0; x < 120; x++)
          assertEquals(expected.getRGB(x, y), actual.getRGB(x, y), "pixel " + x + "," + y);
    }
  }

  @Test
  void noBlockPaintsNothing() {
    BufferedImage image = board();
    Graphics2D g = image.createGraphics();
    MoveBlock.paint(null, g, 0, 0);
    MoveBlock.paint(MoveBlock.centredOn(40, 30, 0, 0, true), g, 0, 0);
    g.dispose();
    BufferedImage untouched = board();
    for (int y = 0; y < 100; y++)
      for (int x = 0; x < 120; x++) assertEquals(untouched.getRGB(x, y), image.getRGB(x, y));
  }
}
