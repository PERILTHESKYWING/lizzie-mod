package featurecat.lizzie.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.util.Locale;
import java.util.Optional;
import javax.swing.plaf.UIResource;
import org.junit.jupiter.api.Test;

class FallbackFontsTest {
  private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

  private static MissingGlyphs.Case missing() {
    Optional<MissingGlyphs.Case> found = MissingGlyphs.find();
    assumeTrue(found.isPresent(), "no installed face lacks glyphs that the Dialog font has");
    return found.get();
  }

  @Test
  void aFaceWithoutTheGlyphsBorrowsThemInsteadOfDrawingBoxes() {
    MissingGlyphs.Case c = missing();
    Font font = FallbackFonts.of(c.family(), Font.PLAIN, 14);

    assertEquals(-1, font.canDisplayUpTo(c.text()), c.family() + " still shows boxes");
    assertEquals(c.family(), font.getFamily(Locale.ROOT), "Latin text keeps the chosen face");
    assertEquals(14, font.getSize());
  }

  @Test
  void boldStillBorrowsMissingGlyphs() {
    MissingGlyphs.Case c = missing();
    Font font = FallbackFonts.of(c.family(), Font.BOLD, 18);

    assertTrue(font.isBold());
    assertEquals(18, font.getSize());
    assertEquals(-1, font.canDisplayUpTo(c.text()));
  }

  @Test
  void latinTextKeepsTheFacesExactMetrics() {
    MissingGlyphs.Case c = missing();
    Font plain = new Font(c.family(), Font.PLAIN, 14);
    Font fallback = FallbackFonts.of(c.family(), Font.PLAIN, 14);

    assertEquals(
        plain.getStringBounds("Lee Sedol 9p", FRC), fallback.getStringBounds("Lee Sedol 9p", FRC));
    assertEquals(
        plain.getLineMetrics("Lee", FRC).getHeight(),
        fallback.getLineMetrics("Lee", FRC).getHeight());
  }

  @Test
  void measuringThePlainFaceFirstDoesNotGiveTheFallbackFontItsWidths() {
    MissingGlyphs.Case c = missing();
    Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
    try {
      // The plain face is measured first, as the rest of the window does with its own fonts.
      Font plain = new Font(c.family(), Font.PLAIN, 23);
      int boxes = g.getFontMetrics(plain).stringWidth(c.text());
      Font fallback = FallbackFonts.of(c.family(), Font.PLAIN, 23);
      float drawn = new TextLayout(c.text(), fallback, g.getFontRenderContext()).getAdvance();

      assertFalse(fallback.equals(plain), "the metrics cache tells them apart");
      assertEquals(drawn, g.getFontMetrics(fallback).stringWidth(c.text()), 2, "boxes: " + boxes);
      assertTrue(fallback.equals(FallbackFonts.of(c.family(), Font.PLAIN, 23)));
      assertFalse(fallback.hasLayoutAttributes(), "drawn on the usual fast path");
    } finally {
      g.dispose();
    }
  }

  @Test
  void aLookAndFeelRefreshDoesNotReplaceTheFont() {
    MissingGlyphs.Case c = missing();

    assertFalse(FallbackFonts.of(c.family(), Font.PLAIN, 14) instanceof UIResource);
    assertFalse(FallbackFonts.of(Font.DIALOG, Font.PLAIN, 14) instanceof UIResource);
  }

  @Test
  void logicalFontsStayAsTheyWere() {
    Font font = FallbackFonts.of(Font.MONOSPACED, Font.ITALIC, 15);

    assertEquals(Font.MONOSPACED, font.getFamily(Locale.ROOT));
    assertEquals(Font.ITALIC, font.getStyle());
    assertEquals(15, font.getSize());
  }
}
