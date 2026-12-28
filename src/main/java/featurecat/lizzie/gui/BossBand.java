package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/** The solid band at the foot of a film: who comes, and what the fight is about. */
final class BossBand {
  private BossBand() {}

  /**
   * @param now the milliseconds since the name begins to show; the job follows it
   */
  static void paint(Graphics2D g, BossView view, String name, String job, double now) {
    Rectangle band = view.band();
    g.setColor(XianjingStyle.LACQUER);
    g.fillRect(band.x, band.y, band.width, band.height);
    int large = view.isSlim() ? 34 : 44;
    int small = view.isSlim() ? 20 : 26;
    line(g, name, true, large, band, band.y + band.height * 0.34, XianjingStyle.PAPER, now);
    line(g, job, false, small, band, band.y + band.height * 0.72, XianjingStyle.BRASS, now - 450);
  }

  private static void line(
      Graphics2D g,
      String text,
      boolean strong,
      int size,
      Rectangle band,
      double middle,
      Color colour,
      double now) {
    double in = StudyMotion.part(now, 0, 300);
    if (in <= 0) return;
    int fits = size;
    g.setFont(StudyUi.font(text, strong, fits));
    while (fits > 14 && g.getFontMetrics().stringWidth(text) > band.width - 40) {
      g.setFont(StudyUi.font(text, strong, --fits));
    }
    FontMetrics metrics = g.getFontMetrics();
    g.setColor(StudyUi.mix(XianjingStyle.LACQUER, colour, in));
    g.drawString(
        text,
        (float) (band.getCenterX() - metrics.stringWidth(text) / 2.0),
        StudyUi.baseline(metrics, (float) middle));
  }
}
