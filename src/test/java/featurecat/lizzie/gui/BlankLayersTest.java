package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class BlankLayersTest {
  private static BufferedImage board() {
    BufferedImage board = new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = board.createGraphics();
    g.setColor(new Color(214, 171, 98));
    g.fillRect(0, 0, 60, 40);
    g.setColor(Color.BLACK);
    g.drawLine(0, 20, 59, 20);
    g.dispose();
    return board;
  }

  private static int[] pixels(BufferedImage image) {
    return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
  }

  @Test
  void skippingABlankLayerDrawsExactlyTheSameFrame() {
    BufferedImage layer = new BufferedImage(50, 30, BufferedImage.TYPE_INT_ARGB);
    BufferedImage blended = board();
    Graphics2D g = blended.createGraphics();
    g.drawImage(layer, 5, 5, null);
    g.dispose();

    BufferedImage skipped = board();
    Graphics2D g2 = skipped.createGraphics();
    BlankLayers layers = new BlankLayers();
    layers.draw(g2, layer, 5, 5);
    g2.dispose();
    assertFalse(layers.isPainted(layer));
    assertArrayEquals(pixels(blended), pixels(skipped));
  }

  @Test
  void aPaintedLayerIsDrawnAndClearedLikeBefore() {
    BlankLayers layers = new BlankLayers();
    BufferedImage layer = new BufferedImage(50, 30, BufferedImage.TYPE_INT_ARGB);
    layers.markPainted(layer);
    Graphics2D lg = layer.createGraphics();
    lg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    lg.setColor(new Color(40, 200, 90, 120));
    lg.fillOval(10, 5, 20, 20);
    lg.dispose();

    BufferedImage expected = board();
    Graphics2D g = expected.createGraphics();
    g.drawImage(layer, 5, 5, null);
    g.dispose();
    BufferedImage actual = board();
    Graphics2D g2 = actual.createGraphics();
    layers.draw(g2, layer, 5, 5);
    g2.dispose();
    assertArrayEquals(pixels(expected), pixels(actual));

    layers.clear(layer);
    assertFalse(layers.isPainted(layer));
    for (int argb : pixels(layer)) assertEquals(0, argb >>> 24, "fully transparent after clear");
  }

  @Test
  void clearingAKnownBlankLayerLeavesItAlone() {
    BlankLayers layers = new BlankLayers();
    BufferedImage layer = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
    layer.setRGB(
        1, 1, 0x80FF0000); // drawn without telling: the owner's contract says this cannot happen
    layers.clear(layer);
    assertEquals(0x80FF0000, layer.getRGB(1, 1), "a layer never marked is taken to be blank");
    layers.markPainted(layer);
    assertTrue(layers.isPainted(layer));
    layers.clear(layer);
    assertEquals(0, layer.getRGB(1, 1));
  }
}
