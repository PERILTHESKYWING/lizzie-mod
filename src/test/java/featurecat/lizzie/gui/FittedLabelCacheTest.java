package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FittedLabelCacheTest {
  private static final int SIZE = 160;
  private static final String[] TEXTS = {"1", "57", "250", "63.4", "1.2k", "-12.5", "W+R", "A"};
  private static final double[] SCALES = {1.0, 1.25, 1.5, 2.0};

  @Test
  void cachedLabelsDrawTheSamePixelsAsTheOldFitting() {
    FittedLabelCache cache = new FittedLabelCache();
    Font base = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    for (double scale : SCALES) {
      for (boolean antialias : new boolean[] {false, true}) {
        for (int style : new int[] {Font.PLAIN, Font.BOLD}) {
          for (String text : TEXTS) {
            for (float maxHeight : new float[] {9f, 17.5f, 31f}) {
              double maxWidth = maxHeight * 1.4;
              BufferedImage expected = blank();
              BufferedImage actual = blank();
              // Draw twice into the cached image so the second draw comes from the cache.
              for (int pass = 0; pass < 2; pass++) {
                actual = blank();
                Graphics2D g = prepare(actual, scale, antialias);
                Font font =
                    cache.drawCentered(g, 60, 50, base, style, text, maxHeight, maxWidth, 0);
                assertEquals(font, g.getFont());
                g.dispose();
              }
              Graphics2D g = prepare(expected, scale, antialias);
              oldDrawString(g, 60, 50, base, style, text, maxHeight, maxWidth, 0);
              g.dispose();
              assertArrayEquals(
                  pixels(expected),
                  pixels(actual),
                  text + " scale " + scale + " aa " + antialias + " style " + style + " h "
                      + maxHeight);
            }
          }
        }
      }
    }
  }

  @Test
  void topAndBottomAnchorsMatchTheOldFitting() {
    FittedLabelCache cache = new FittedLabelCache();
    Font base = new Font(Font.SERIF, Font.PLAIN, 12);
    for (int anchor : new int[] {-1, 0, 1}) {
      BufferedImage expected = blank();
      BufferedImage actual = blank();
      Graphics2D g = prepare(expected, 1.5, true);
      oldDrawString(g, 70, 40, base, Font.BOLD, "123", 20f, 30, anchor);
      g.dispose();
      g = prepare(actual, 1.5, true);
      cache.drawCentered(g, 70, 40, base, Font.BOLD, "123", 20f, 30, anchor);
      g.dispose();
      assertArrayEquals(pixels(expected), pixels(actual), "anchor " + anchor);
    }
  }

  @Test
  void fittedWidthAndMetricsMatchFontMetrics() {
    FittedLabelCache cache = new FittedLabelCache();
    Font base = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    Graphics2D g = prepare(blank(), 1.25, true);
    FittedLabelCache.Fitted label = cache.fit(g, base, Font.PLAIN, "88.8", 14f, 22);
    FontMetrics fm = g.getFontMetrics(label.font);
    assertEquals(fm.stringWidth("88.8"), label.width);
    assertEquals(fm.getAscent(), label.ascent);
    assertEquals(fm.getDescent(), label.descent);
    assertTrue(label.font.getAttributes().get(TextAttribute.KERNING) != null);
    g.dispose();
  }

  @Test
  void aLabelIsLaidOutOncePerRenderContext() {
    FittedLabelCache cache = new FittedLabelCache();
    Font base = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    Graphics2D plain = prepare(blank(), 1.0, false);
    Graphics2D smooth = prepare(blank(), 1.0, true);
    Graphics2D scaled = prepare(blank(), 2.0, true);
    FittedLabelCache.Fitted first = cache.fit(plain, base, Font.PLAIN, "42", 12f, 20);
    assertSame(first, cache.fit(plain, base, Font.PLAIN, "42", 12f, 20));
    assertNotSame(first, cache.fit(smooth, base, Font.PLAIN, "42", 12f, 20));
    assertNotSame(first, cache.fit(scaled, base, Font.PLAIN, "42", 12f, 20));
    assertNotSame(first, cache.fit(plain, base, Font.BOLD, "42", 12f, 20));
    assertNotSame(first, cache.fit(plain, base, Font.PLAIN, "42", 13f, 20));
    assertEquals(5, cache.size());
    assertSame(cache.kerned(base, Font.BOLD), cache.kerned(base, Font.BOLD));
    plain.dispose();
    smooth.dispose();
    scaled.dispose();
  }

  @Test
  void theCacheStaysBounded() {
    FittedLabelCache cache = new FittedLabelCache();
    Font base = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    Graphics2D g = prepare(blank(), 1.0, true);
    for (int i = 0; i < FittedLabelCache.MAX_ENTRIES + 200; i++) {
      cache.fit(g, base, Font.PLAIN, Integer.toString(i), 12f, 20);
    }
    assertEquals(FittedLabelCache.MAX_ENTRIES, cache.size());
    g.dispose();
  }

  @Test
  void emptyTextDrawsNothingButKeepsTheFittedFont() {
    FittedLabelCache cache = new FittedLabelCache();
    BufferedImage image = blank();
    Graphics2D g = prepare(image, 1.0, true);
    Font font =
        cache.drawCentered(g, 50, 50, new Font(Font.SANS_SERIF, Font.PLAIN, 12), 0, "", 15f, 20, 0);
    assertEquals(15f, font.getSize2D());
    g.dispose();
    assertArrayEquals(pixels(blank()), pixels(image));
  }

  /** The fitting BoardRenderer, SubBoardRenderer and FloatBoardRenderer did before the cache. */
  private static void oldDrawString(
      Graphics2D g,
      int x,
      int y,
      Font fontBase,
      int style,
      String string,
      float maximumFontHeight,
      double maximumFontWidth,
      int aboveOrBelow) {
    Font font =
        fontBase
            .deriveFont(style, 100)
            .deriveFont(Map.of(TextAttribute.KERNING, TextAttribute.KERNING_ON));
    FontMetrics fm = g.getFontMetrics(font);
    font = font.deriveFont((float) (font.getSize2D() * maximumFontWidth / fm.stringWidth(string)));
    font = font.deriveFont(Math.min(maximumFontHeight, font.getSize()));
    g.setFont(font);
    fm = g.getFontMetrics(font);
    int height = fm.getAscent() - fm.getDescent();
    int verticalOffset;
    if (aboveOrBelow == -1) {
      verticalOffset = height / 2;
    } else if (aboveOrBelow == 1) {
      verticalOffset = -height / 2;
    } else {
      verticalOffset = 0;
    }
    g.drawString(string, x - fm.stringWidth(string) / 2, y + height / 2 + verticalOffset);
  }

  private static BufferedImage blank() {
    BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    g.setColor(new Color(214, 180, 120));
    g.fillRect(0, 0, SIZE, SIZE);
    g.dispose();
    return image;
  }

  private static Graphics2D prepare(BufferedImage image, double scale, boolean antialias) {
    Graphics2D g = image.createGraphics();
    g.scale(scale, scale);
    g.setRenderingHint(
        RenderingHints.KEY_ANTIALIASING,
        antialias ? RenderingHints.VALUE_ANTIALIAS_ON : RenderingHints.VALUE_ANTIALIAS_OFF);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.setColor(new Color(20, 20, 20, 200));
    return g;
  }

  private static int[] pixels(BufferedImage image) {
    return image.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
  }
}
