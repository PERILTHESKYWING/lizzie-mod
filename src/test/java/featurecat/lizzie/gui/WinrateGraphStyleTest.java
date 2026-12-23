package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class WinrateGraphStyleTest {
  @Test
  void aLabelSitsOnABackdropUnderTheCurvesWithTheCurveClearedBehindIt() {
    BufferedImage curves = new BufferedImage(120, 40, BufferedImage.TYPE_INT_ARGB);
    BufferedImage background = new BufferedImage(120, 40, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = curves.createGraphics();
    Graphics2D backdrop = background.createGraphics();
    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
    g.setColor(Color.MAGENTA);
    g.fillRect(0, 18, 120, 3); // a curve crossing the label
    g.setColor(Color.WHITE);

    WinrateGraphStyle.label(g, backdrop, "50.0", 20, 25);
    g.dispose();
    backdrop.dispose();

    int beforeText = 18; // inside the backdrop's left padding, under the crossing curve
    assertEquals(0, curves.getRGB(beforeText, 19) >>> 24, "the curve is cleared under the label");
    assertEquals(
        WinrateGraphStyle.LABEL_BACKDROP.getAlpha(), background.getRGB(beforeText, 19) >>> 24);
    assertEquals(Color.MAGENTA.getRGB(), curves.getRGB(110, 19), "the curve stays elsewhere");
    assertTrue(hasColor(curves, Color.WHITE), "the text is on the curve layer");
  }

  @Test
  void aLabelAtTheLastMoveKeepsItsBackdropInsideTheGraph() {
    java.awt.Rectangle bounds = WinrateGraphStyle.labelBounds(new int[] {0, 0, 200, 120});
    java.awt.Rectangle atTheEdge = new java.awt.Rectangle(180, 118, 40, 16);
    java.awt.Rectangle placed =
        WinrateGraph.placeGraphLabelBox(atTheEdge, bounds, new java.util.ArrayList<>());
    assertTrue(placed.x + placed.width + WinrateGraphStyle.LABEL_PAD < 200, placed.toString());
    assertTrue(placed.y + placed.height < 120, placed.toString());
  }

  @Test
  void aLabelStaysAboveItsOwnMarkerAndMovesOffTheOtherOne() {
    java.awt.Rectangle bounds = WinrateGraphStyle.labelBounds(new int[] {0, 0, 200, 120});
    // the winrate's label above its point at y = 60: text 16 high, 4 of it below the digits
    java.awt.Rectangle label = new java.awt.Rectangle(80, 42, 40, 16);
    java.util.List<java.awt.Rectangle> own =
        new java.util.ArrayList<>(java.util.List.of(WinrateGraphStyle.markerBox(100, 60)));
    assertEquals(label, WinrateGraph.placeGraphLabelBox(label, bounds, own));
    // the score marker sits on that label
    java.awt.Rectangle score = WinrateGraphStyle.markerBox(100, 50);
    java.awt.Rectangle placed =
        WinrateGraph.placeGraphLabelBox(label, bounds, java.util.List.of(score));
    assertTrue(placed.y + placed.height <= 50, placed.toString());
  }

  @Test
  void withoutABackdropLayerOnlyTheTextIsDrawn() {
    BufferedImage curves = new BufferedImage(120, 40, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = curves.createGraphics();
    g.setColor(Color.MAGENTA);
    g.fillRect(0, 18, 120, 3);
    g.setColor(Color.WHITE);
    WinrateGraphStyle.label(g, null, "50.0", 20, 25);
    g.dispose();
    assertEquals(Color.MAGENTA.getRGB(), curves.getRGB(18, 19));
  }

  private static boolean hasColor(BufferedImage image, Color color) {
    for (int y = 0; y < image.getHeight(); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        if (image.getRGB(x, y) == color.getRGB()) return true;
      }
    }
    return false;
  }
}
