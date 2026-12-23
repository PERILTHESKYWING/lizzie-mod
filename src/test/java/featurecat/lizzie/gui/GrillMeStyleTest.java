package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.training.GrillVerdict;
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
  void textReadsOnTheGroundTheCardsAndEveryRating() {
    for (Color ground : List.of(GrillMeStyle.GROUND, GrillMeStyle.CARD)) {
      assertContrast(7, GrillMeStyle.TEXT, ground);
      assertContrast(4.5, GrillMeStyle.MUTED, ground);
    }
    assertContrast(7, GrillMeStyle.ON_COLOR, GrillMeStyle.INK);
    for (GrillVerdict verdict : GrillVerdict.values()) {
      // Large bold text only.
      assertContrast(3, GrillMeStyle.ON_COLOR, GrillMeStyle.verdictColor(verdict, false));
    }
  }

  private static void assertContrast(double least, Color text, Color ground) {
    double a = luminance(text) + 0.05;
    double b = luminance(ground) + 0.05;
    double contrast = Math.max(a, b) / Math.min(a, b);
    assertTrue(contrast >= least, text + " on " + ground + ": " + contrast);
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
