package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class CoachPaintTest {
  private static final FontMetrics METRICS =
      new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB)
          .createGraphics()
          .getFontMetrics(new Font(Font.DIALOG, Font.PLAIN, 14));

  @Test
  void chineseFillsTheLineAfterALatinWord() {
    String text = "和 AI 推荐一致。这里是难点：同水平棋手 38% 能找到好棋，你找到了。";

    List<String> lines = CoachPaint.wrap(text, METRICS, METRICS.stringWidth("和 AI 推荐一致。这里"));

    assertTrue(lines.get(0).startsWith("和 AI 推荐一致"), "first line: " + lines.get(0));
  }

  @Test
  void noLineStartsWithAFullStopOrAComma() {
    String text = "難しい局面でした。同じレベルで好手を見つけるのは三割、あなたは見つけました。";

    for (int width = 40; width < 400; width += 7) {
      for (String line : CoachPaint.wrap(text, METRICS, width)) {
        assertFalse(line.startsWith("。") || line.startsWith("、"), width + ": " + line);
      }
    }
  }

  @Test
  void englishAndKoreanBreakBetweenWordsAndEveryLineFits() {
    for (String text :
        List.of(
            "A hard spot: 38% of players at this level find a good move, and you did.",
            "어려운 장면이었습니다. 같은 수준에서 38%만 좋은 수를 찾는데, 당신은 찾았습니다.")) {
      for (int width = 120; width < 500; width += 13) {
        List<String> lines = CoachPaint.wrap(text, METRICS, width);
        assertEquals(text, String.join(" ", lines), "width " + width);
        for (String line : lines) {
          assertTrue(METRICS.stringWidth(line) <= width, width + ": " + line);
        }
      }
    }
  }

  @Test
  void aWordWiderThanTheLineIsCut() {
    List<String> lines = CoachPaint.wrap("unbreakable", METRICS, METRICS.stringWidth("unbr"));

    assertEquals("unbreakable", String.join("", lines));
    assertTrue(lines.size() > 1);
  }

  @Test
  void nothingGivesNoLines() {
    assertTrue(CoachPaint.wrap("", METRICS, 100).isEmpty());
    assertTrue(CoachPaint.wrap(null, METRICS, 100).isEmpty());
  }
}
