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
import java.util.Map;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

class ProgressRidgeTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
  private static final ProgressTexts TEXTS =
      new ProgressTexts(ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US));

  private static ProgressRidge ridge(double... levels) {
    List<SkillTrack.Point> points = new ArrayList<>();
    long day = TODAY.toEpochDay() - levels.length;
    for (int i = 0; i < levels.length; i++) {
      points.add(
          new SkillTrack.Point(i, day + i, levels[i], levels[i], 0.5, levels[i], 0.5, levels[i]));
    }
    return new ProgressRidge(new SkillTrack(points, 0), TODAY.minusDays(30), TODAY);
  }

  @Test
  void theNextGradeIsInSight() {
    ProgressRidge ridge = ridge(3.1, 3.2, 3.15);
    assertTrue(ridge.high > 4 && ridge.low < 3.1);
    // above the top there is none
    assertTrue(ridge(11.2, 11.3).high < 12);
  }

  @Test
  void everyGameWonIsAPineThatComesUpAsThePathReachesIt() {
    // two games were won, the last days ago; the third is not known to the hill
    Map<Integer, Double> won = Map.of(0, 0.2, 1, 1.0, 77, 1.0);
    ProgressRidge bare = ridge(2, 2.2, 2.4, 2.4, 2.5, 2.6, 2.6, 2.7, 2.8, 2.8);
    ProgressRidge wooded = ridge(2, 2.2, 2.4, 2.4, 2.5, 2.6, 2.6, 2.7, 2.8, 2.8).pines(won);
    assertEquals(0, differs(bare, wooded, 0.3), "the path has not come so far yet");
    int all = differs(bare, wooded, 1);
    assertTrue(all > 60, "pines stand where games were won: " + all);
    ProgressRidge one = ridge(2, 2.2, 2.4, 2.4, 2.5, 2.6, 2.6, 2.7, 2.8, 2.8).pines(Map.of(0, 0.2));
    assertTrue(differs(bare, one, 1) < all);
  }

  /** The hill is lost in the mist after today: it must not end in a wall, like a cut picture. */
  @Test
  void theHillDoesNotEndInAWall() {
    for (double drawn : new double[] {0.5, 1}) {
      BufferedImage image = drawing(ridge(2, 2.2, 2.4, 2.4, 2.5, 2.6, 2.6, 2.7), drawn);
      int end = (int) ((600 - ProgressRidge.AHEAD) * drawn);
      int most = 0;
      for (int x = end - 10; x < end + 85; x++) {
        int here = image.getRGB(x, 235) >> 8 & 255;
        int next = image.getRGB(x + 1, 235) >> 8 & 255;
        most = Math.max(most, Math.abs(here - next));
      }
      assertTrue(most <= 12, "a step of " + most + " beside the path's end");
      assertEquals(0, image.getRGB(end + 88, 235) & 0xffffff, "nothing is known of tomorrow");
    }
  }

  private static int differs(ProgressRidge a, ProgressRidge b, double drawn) {
    BufferedImage one = drawing(a, drawn);
    BufferedImage other = drawing(b, drawn);
    int n = 0;
    for (int y = 0; y < one.getHeight(); y++) {
      for (int x = 0; x < one.getWidth(); x++) if (one.getRGB(x, y) != other.getRGB(x, y)) n++;
    }
    return n;
  }

  private static BufferedImage drawing(ProgressRidge ridge, double drawn) {
    BufferedImage image = new BufferedImage(600, 260, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    ridge.paint(g, TEXTS, new Rectangle2D.Double(0, 0, 600, 260), 60, 180, drawn, null);
    g.dispose();
    return image;
  }

  @Test
  void growsFromNothingToToday() {
    BufferedImage image = new BufferedImage(300, 160, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    ProgressRidge ridge = ridge(-3, -2, 1, 2);
    Rectangle2D area = new Rectangle2D.Double(0, 0, 300, 160);
    for (int i = 0; i <= 400; i++) {
      assertEquals(-1, ridge.paint(g, TEXTS, area, 40, 120, i / 400.0, null));
    }
    g.dispose();
  }
}
