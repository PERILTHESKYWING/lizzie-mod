package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rating.SkillTrack;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

class ProgressRidgeTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  private static ProgressRidge ridge(double... levels) {
    List<SkillTrack.Point> points = new ArrayList<>();
    long day = TODAY.toEpochDay() - levels.length;
    for (int i = 0; i < levels.length; i++) {
      points.add(
          new SkillTrack.Point(
              i, day + i, levels[i], levels[i], 0.5, levels[i], 0.5, levels[i]));
    }
    return new ProgressRidge(new SkillTrack(points), TODAY.minusDays(30), TODAY);
  }

  @Test
  void theNextGradeIsInSight() {
    ProgressRidge ridge = ridge(3.1, 3.2, 3.15);
    assertTrue(ridge.high > 4 && ridge.low < 3.1);
    // above the top there is none
    assertTrue(ridge(11.2, 11.3).high < 12);
  }

  @Test
  void growsFromNothingToToday() {
    ProgressTexts texts =
        new ProgressTexts(ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US));
    BufferedImage image = new BufferedImage(300, 160, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    ProgressRidge ridge = ridge(-3, -2, 1, 2);
    Rectangle2D area = new Rectangle2D.Double(0, 0, 300, 160);
    for (int i = 0; i <= 400; i++) {
      assertEquals(-1, ridge.paint(g, texts, area, 40, 120, i / 400.0, null));
    }
    g.dispose();
  }
}
