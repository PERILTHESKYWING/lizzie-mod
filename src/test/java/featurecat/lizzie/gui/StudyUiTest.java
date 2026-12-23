package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StudyUiTest {
  private static FontMetrics metrics(String text, int size) {
    Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
    try {
      return g.getFontMetrics(StudyUi.font(text, false, size));
    } finally {
      g.dispose();
    }
  }

  @Test
  void theTypefaceIsBundledAndOtherScriptsFallBack() {
    assertEquals("Barlow Semi Condensed Medium", StudyUi.font("Slip", false, 17).getFontName());
    String chinese = "\u5999\u624b";
    String fallback = StudyUi.font(chinese, true, 22).getFontName();
    assertFalse(fallback.startsWith("Barlow"), fallback + " has no Chinese letters");
    assertTrue(StudyUi.font("\u22125.0\u2026", false, 22).canDisplayUpTo("\u22125.0\u2026") < 0);
  }

  @Test
  void wrapsAtSpacesAndBetweenChineseLetters() {
    String text = "Q4 was the move. Most 1d players find it.";
    FontMetrics metrics = metrics(text, 17);
    List<String> lines = StudyUi.wrap(metrics, text, 120);
    assertTrue(lines.size() > 1);
    assertEquals(text, String.join(" ", lines));
    for (String line : lines) assertTrue(metrics.stringWidth(line) <= 120, line);

    String chinese =
        "\u6b63\u89e3\u662f Q4\u3002\u4f60\u7684\u5bf9\u624b\u5728\u8fd9\u91cc\u4e0b\u4e86\u3002";
    metrics = metrics(chinese, 17);
    lines = StudyUi.wrap(metrics, chinese, 90);
    assertTrue(lines.size() > 1);
    for (String line : lines) assertFalse(line.startsWith("\u3002"), "no line starts with a stop");
  }

  @Test
  void pointsHaveOneDecimalAndARealMinus() {
    assertEquals("+4.0", StudyUi.points(4.04));
    assertEquals("\u22122.5", StudyUi.points(-2.5));
    assertEquals("0.0", StudyUi.points(-0.01));
  }

  @Test
  void aMovementRunsToItsEndOnceAndStops() {
    long[] now = {1000};
    StudyMotion motion = new StudyMotion(() -> now[0]);
    List<Double> frames = new ArrayList<>();
    int[] ended = {0};
    motion.play(200, frames::add, () -> ended[0]++);
    now[0] = 1100;
    motion.tick();
    now[0] = 1300;
    motion.tick();
    assertEquals(List.of(0.0, 0.5, 1.0), frames);
    assertEquals(1, ended[0]);
    assertFalse(motion.isRunning());
  }
}
