package featurecat.lizzie.gui;

import featurecat.lizzie.boss.Boss;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;

/** The round pictures of the guards, and the stones the player has taken from them. */
final class BossFaces {
  private BossFaces() {}

  /**
   * @param mist how much of the face the mist hides, from 0 to 1
   */
  static void face(
      Graphics2D g, BossArt art, Boss boss, double x, double y, int size, double mist) {
    java.awt.Shape clip = g.getClip();
    g.clip(new Ellipse2D.Double(x, y, size, size));
    art.cover(g, "face-" + boss.id(), (int) x, (int) y, size + 1, size + 1, 0.5, 0.5);
    if (mist > 0) {
      g.setColor(StudyUi.alpha(BossArt.MIST, mist));
      g.fill(new Ellipse2D.Double(x, y, size, size));
    }
    g.setClip(clip);
  }

  /** The line around a face; it also hides that the picture ends in steps. */
  static void edge(Graphics2D g, double x, double y, int size, Color colour, float wide) {
    g.setStroke(new BasicStroke(wide));
    g.setColor(colour);
    g.draw(new Ellipse2D.Double(x, y, size, size));
  }

  /**
   * A white stone for a win, another for one without a step back, another for one without a slip.
   *
   * @param x the middle of all of them
   */
  static void stones(Graphics2D g, int marks, double x, double y, double r) {
    for (int i = 0; i < marks; i++) stone(g, x + (i - (marks - 1) / 2.0) * r * 2.3, y, r);
  }

  private static void stone(Graphics2D g, double x, double y, double r) {
    g.setColor(new Color(30, 44, 36, 90));
    g.fill(new Ellipse2D.Double(x - r + 0.5, y - r + 1.5, 2 * r, 2 * r));
    g.setColor(new Color(0xFB, 0xFA, 0xF4));
    g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    g.setStroke(new BasicStroke(1));
    g.setColor(new Color(0x9A, 0x9C, 0x90));
    g.draw(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
  }
}
