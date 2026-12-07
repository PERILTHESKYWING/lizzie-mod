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
  void thePanelSurfaceIsTheThemeBoardDarkenedSoItChangesWithTheTheme() {
    BufferedImage light = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
    BufferedImage dark = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < 40; y++) {
      for (int x = 0; x < 40; x++) {
        light.setRGB(x, y, (x / 10) % 2 == 0 ? 0xe8c48a : 0xb8894f);
        dark.setRGB(x, y, 0x3a4a5a);
      }
    }

    BufferedImage wood = GrillMeStyle.surface(light, 360, 600);
    BufferedImage slate = GrillMeStyle.surface(dark, 360, 600);

    assertEquals(360, wood.getWidth());
    assertEquals(600, wood.getHeight());
    assertTrue(wood.getRGB(10, 300) != wood.getRGB(100, 300), "the grain shows through");
    assertTrue(wood.getRGB(10, 300) != slate.getRGB(10, 300), "another theme, another surface");
    Color sample = new Color(wood.getRGB(10, 300));
    int distance =
        Math.abs(sample.getRed() - GrillMeStyle.BACKGROUND.getRed())
            + Math.abs(sample.getGreen() - GrillMeStyle.BACKGROUND.getGreen())
            + Math.abs(sample.getBlue() - GrillMeStyle.BACKGROUND.getBlue());
    assertTrue(distance < 120, "stays dark enough for the text: " + sample);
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
