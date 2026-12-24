package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class GrillMeStyleTest {
  private static Graphics2D graphics() {
    return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
  }

  @Test
  void thePaintingShipsAndCoversThePanelKeepingItsBottom() {
    BufferedImage painting = GrillScenery.painting();
    assertTrue(painting != null && painting.getWidth() > 300, "the painting of the pines loads");

    BufferedImage source = new BufferedImage(40, 80, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < 80; y++) {
      for (int x = 0; x < 40; x++) {
        source.setRGB(x, y, y < 40 ? 0x2040ff : 0x20c040);
      }
    }
    BufferedImage wide = GrillScenery.cover(source, 360, 300);
    assertEquals(360, wide.getWidth());
    assertEquals(300, wide.getHeight());
    assertEquals(0x20c040, wide.getRGB(180, 299) & 0xffffff, "the bottom stays in view");
    BufferedImage tall = GrillScenery.cover(source, 360, 1000);
    assertEquals(0x20c040, tall.getRGB(5, 990) & 0xffffff, "covers the full width");
  }

  @Test
  void theCardsCloseOverThePaintingSoTheirTextReads() {
    BufferedImage panel = GrillScenery.cover(360, 960);
    Color lightest = Color.BLACK;
    for (int y = 0; y < 960; y += 10) {
      for (int x = 0; x < 360; x += 10) {
        Color here = new Color(panel.getRGB(x, y));
        if (luminance(here) > luminance(lightest)) lightest = here;
      }
    }
    for (Color card :
        new Color[] {GrillMeStyle.CARD, GrillMeStyle.CARD_HOVER, GrillMeStyle.CARD_PRESSED}) {
      BufferedImage one = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = one.createGraphics();
      g.setColor(lightest);
      g.fillRect(0, 0, 1, 1);
      g.setColor(card);
      g.fillRect(0, 0, 1, 1);
      g.dispose();
      double ground = luminance(new Color(one.getRGB(0, 0))) + 0.05;
      assertTrue((luminance(GrillMeStyle.TEXT) + 0.05) / ground >= 5.5, "text on " + card);
      assertTrue((luminance(GrillMeStyle.ACCENT) + 0.05) / ground >= 4.5, "the hint on " + card);
    }
  }

  @Test
  void everyRatingReadsOnTheDarkCards() {
    Color card = new Color(GrillMeStyle.CARD.getRGB());
    for (Color rating :
        new Color[] {
          GrillMeStyle.PERFECT,
          GrillMeStyle.GREAT,
          GrillMeStyle.GOOD,
          GrillMeStyle.BETTER,
          GrillMeStyle.MISS,
          GrillMeStyle.GOLD,
          GrillMeStyle.MUTED
        }) {
      double onCard = (luminance(rating) + 0.05) / (luminance(card) + 0.05);
      assertTrue(onCard >= 4.5, rating + " on the card: " + onCard);
      double glyph = (luminance(rating) + 0.05) / (luminance(GrillMeStyle.ON_COLOR) + 0.05);
      assertTrue(glyph >= 4.5, "the dark sign on " + rating + ": " + glyph);
    }
  }

  @Test
  void theEnsoIsDrawnRoundTheBadgeAndNeverCloses() {
    BufferedImage image = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    GrillMeStyle.paintEnso(g, 40, 40, 26, 0, Color.WHITE);
    assertEquals(0, painted(image), "nothing before the brush touches the paper");
    GrillMeStyle.paintEnso(g, 40, 40, 26, 0.5, Color.WHITE);
    int half = painted(image);
    assertTrue(half > 0);
    GrillMeStyle.paintEnso(g, 40, 40, 26, 1, Color.WHITE);
    assertTrue(painted(image) > half, "it goes on round");
    assertEquals(0, image.getRGB(40, 40) >>> 24, "the badge stays free");
    g.dispose();
  }

  private static int painted(BufferedImage image) {
    int count = 0;
    for (int y = 0; y < image.getHeight(); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        if (image.getRGB(x, y) >>> 24 != 0) count++;
      }
    }
    return count;
  }

  private static double luminance(Color color) {
    double[] c = {color.getRed() / 255.0, color.getGreen() / 255.0, color.getBlue() / 255.0};
    for (int i = 0; i < 3; i++) {
      c[i] = c[i] <= 0.03928 ? c[i] / 12.92 : Math.pow((c[i] + 0.055) / 1.055, 2.4);
    }
    return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
  }

  @Test
  void closingPunctuationNeverStartsALine() {
    Graphics2D g = graphics();
    String text = "实战中白方下在 A4，损失了 11%(3.5目)。";
    int full =
        GrillMeStyle.wrap(g, List.of(new GrillMeStyle.Run(text, Color.WHITE, false)), 14, 10_000)
            .get(0)
            .width();
    for (int width = full / 3; width < full; width++) {
      List<GrillMeStyle.Line> lines =
          GrillMeStyle.wrap(g, List.of(new GrillMeStyle.Run(text, Color.WHITE, false)), 14, width);
      for (int i = 1; i < lines.size(); i++) {
        String first = lines.get(i).runs().get(0).text();
        assertFalse("。，)）".contains(first), "line " + i + " starts with " + first + " at " + width);
      }
    }
  }

  @Test
  void tokensOfMixedScriptsAreMeasuredWithTheFontTheyArePaintedIn() {
    Graphics2D g = graphics();
    List<GrillMeStyle.Line> lines =
        GrillMeStyle.wrap(
            g, List.of(new GrillMeStyle.Run("11%(3.5目)", Color.WHITE, true)), 14, 10_000);
    GrillMeStyle.Line line = lines.get(0);
    for (int i = 1; i < line.runs().size(); i++) {
      String previous = line.runs().get(i - 1).text();
      int previousWidth =
          g.getFontMetrics(GrillMeStyle.font(previous, Font.BOLD, 14)).stringWidth(previous);
      assertEquals(
          line.offsets().get(i - 1) + previousWidth,
          (int) line.offsets().get(i),
          "\"" + line.runs().get(i).text() + "\" starts where \"" + previous + "\" ends");
    }
  }

  @Test
  void aFontIsFoundForASignTheScriptsFontLacks() {
    Font font = GrillMeStyle.font("−4.1 目", Font.PLAIN, 13);
    Font han = GrillMeStyle.font("目", Font.PLAIN, 13);
    assertTrue(
        font.canDisplayUpTo("−4.1 目") < 0 || han.canDisplayUpTo("−4.1 目") >= 0,
        "a font that shows the whole text is used when one exists");
  }
}
