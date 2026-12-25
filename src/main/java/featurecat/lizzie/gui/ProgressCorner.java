package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;

/**
 * A corner of a board on which every kifu that comes in is a stone: held over it while files are
 * dragged, and put down one after another when they are let go.
 */
final class ProgressCorner {
  static final int LINES = 7;

  /** The wood outside the lines, in points. */
  private static final double EDGE = 0.75;

  /** Where the stones go, the first ones where a player would begin. */
  private static final int[][] POINTS = {
    {3, 3}, {2, 5}, {5, 2}, {5, 5}, {2, 2}, {3, 5}, {5, 3}, {4, 6}, {6, 4}, {1, 4}, {4, 1}, {6, 6},
    {1, 1}, {4, 4}, {1, 6}, {6, 1}, {3, 1}, {1, 3}, {5, 6}, {6, 5}, {2, 4}, {4, 2}, {3, 6}, {6, 3},
    {2, 6}
  };

  /** The most stones that fit; more games than that are only counted. */
  static final int MOST = POINTS.length;

  /** The part of the whole movement in which one stone falls. */
  private static final double FALL = 0.3;

  private ProgressCorner() {}

  static int millis(int stones) {
    return 420 + 90 * Math.min(MOST, stones);
  }

  /**
   * Draws the corner with its stones.
   *
   * @param stones how many lie there, or fall while {@code t} goes from 0 to 1
   */
  static void paint(Graphics2D g, double x, double y, double side, int stones, double t) {
    Shape clip = g.getClip();
    ProgressBoard.wood(g, x, y, side, side);
    g.clip(new Rectangle2D.Double(x, y, side, side));
    double cell = cell(side);
    g.setColor(ProgressBoard.LINES);
    for (int i = 0; i < LINES; i++) {
      double p = cell * (EDGE + i);
      g.setStroke(new BasicStroke(i == 0 || i == LINES - 1 ? 2f : 1.1f));
      g.draw(new Line2D.Double(x + cell * EDGE, y + p, x + side - cell * EDGE, y + p));
      g.draw(new Line2D.Double(x + p, y + cell * EDGE, x + p, y + side - cell * EDGE));
    }
    double r = 2.6;
    g.fill(new Ellipse2D.Double(at(x, 3, cell) - r, at(y, 3, cell) - r, 2 * r, 2 * r));
    g.setClip(clip);
    int n = Math.min(MOST, stones);
    for (int i = 0; i < n; i++) {
      double from = n == 1 ? 0 : (1 - FALL) * i / (n - 1);
      double down = StudyMotion.part(t, from, from + FALL);
      if (down <= 0) continue;
      stone(g, at(x, POINTS[i][0], cell), at(y, POINTS[i][1], cell), cell, i % 2 == 0, down);
    }
  }

  private static double at(double start, int line, double cell) {
    return start + cell * (EDGE + line);
  }

  static double cell(double side) {
    return side / (LINES - 1 + 2 * EDGE);
  }

  /** A stone on its way down: nearer the eye it is larger, and it settles without a bounce. */
  private static void stone(
      Graphics2D g, double x, double y, double cell, boolean black, double down) {
    double high = (1 - down) * (1 - down);
    Composite before = g.getComposite();
    if (down < 0.5) {
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (2 * down)));
    }
    ProgressStyle.stone(g, x, y - high * cell * 1.6, cell * 0.47 * (1 + high * 0.55), black);
    g.setComposite(before);
  }
}
