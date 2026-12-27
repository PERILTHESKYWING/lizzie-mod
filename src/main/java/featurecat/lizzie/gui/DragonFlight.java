package featurecat.lizzie.gui;

import java.util.ArrayList;
import java.util.List;

/**
 * The way through the air from one place and direction to another in two wide bends with a straight
 * piece between them, for a body that cannot turn on the spot. Of the four such ways it takes the
 * short one that stays on the screen.
 */
final class DragonFlight {
  private static final double AROUND = 2 * Math.PI;

  private DragonFlight() {}

  /**
   * @param from x, y and the direction at the start
   * @param to the same at the end
   * @param bend the radius of the bends
   * @param width how far the screen goes to the right, and {@code height} down
   * @return points along the way as x, y, without the start and the end
   */
  static List<double[]> way(double[] from, double[] to, double bend, int width, int height) {
    List<double[]> best = List.of();
    double least = Double.POSITIVE_INFINITY;
    for (int first = -1; first <= 1; first += 2) {
      for (int last = -1; last <= 1; last += 2) {
        List<double[]> way = bends(from, to, bend, first, last);
        if (way == null) continue;
        double cost = 0;
        double[] before = from;
        for (double[] p : way) {
          double out =
              Math.max(0, Math.max(Math.max(-p[0], p[0] - width), Math.max(-p[1], p[1] - height)));
          cost += Math.hypot(p[0] - before[0], p[1] - before[1]) * (1 + out / bend);
          before = p;
        }
        if (cost < least) {
          least = cost;
          best = way;
        }
      }
    }
    return best;
  }

  /**
   * @param first 1 when the first bend turns to the right, -1 to the left
   * @param last the same for the second bend
   */
  private static List<double[]> bends(
      double[] from, double[] to, double bend, int first, int last) {
    double ax = from[0] - Math.sin(from[2]) * bend * first;
    double ay = from[1] + Math.cos(from[2]) * bend * first;
    double bx = to[0] - Math.sin(to[2]) * bend * last;
    double by = to[1] + Math.cos(to[2]) * bend * last;
    double apart = Math.hypot(bx - ax, by - ay);
    double turn = Math.atan2(by - ay, bx - ax);
    if (first != last) {
      if (apart < 2 * bend) return null;
      turn += first * Math.asin(2 * bend / apart);
    }
    double out = turned(turn - from[2], first);
    double in = turned(to[2] - turn, last);
    List<double[]> way = new ArrayList<>();
    arc(way, ax, ay, bend, from[2], out, first, true);
    double sx = ax + Math.sin(turn) * bend * first;
    double sy = ay - Math.cos(turn) * bend * first;
    double ex = bx + Math.sin(turn) * bend * last;
    double ey = by - Math.cos(turn) * bend * last;
    double straight = Math.hypot(ex - sx, ey - sy);
    int steps = (int) (straight / (bend * 0.5));
    for (int i = 1; i <= steps; i++) {
      double t = i / (steps + 1.0);
      way.add(new double[] {sx + (ex - sx) * t, sy + (ey - sy) * t});
    }
    arc(way, bx, by, bend, turn, in, last, false);
    return way;
  }

  /** The angle to turn through, always the way round that {@code side} says. */
  private static double turned(double angle, int side) {
    double turn = side * angle % AROUND;
    if (turn < 0) turn += AROUND;
    return turn > AROUND - 1e-6 ? 0 : turn;
  }

  private static void arc(
      List<double[]> way,
      double x,
      double y,
      double bend,
      double from,
      double turn,
      int side,
      boolean withEnd) {
    int steps = Math.max(1, (int) Math.ceil(turn / 0.35));
    for (int i = withEnd ? 1 : 0; i < steps + (withEnd ? 1 : 0); i++) {
      if (turn < 1e-6) break;
      double at = from + side * turn * i / steps;
      way.add(
          new double[] {x + Math.sin(at) * bend * side, y - Math.cos(at) * bend * side});
    }
  }
}
