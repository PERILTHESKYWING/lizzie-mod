package featurecat.lizzie.gui;

import featurecat.lizzie.house.House;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.house.Sorting;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Everybody of the library in the four quarters of a coat of arms, one for each house. Houses that
 * are opposites (far or close, high or low) lie across from one another, so the nearer somebody
 * stands to a corner, the more they are of that house, and in the middle they are of none much. The
 * player is the black stone.
 */
final class HouseMap {
  /** One spread between players takes this part of the way to the edge, two of them less. */
  private static final double BEND = 1.7;

  private static final double CREST = 54;

  /** Between a crest and the edges. */
  private static final double EDGE = 12;

  /** Between the quarters. */
  private static final double SEAM = 4;

  private static final int NAMED = 60;

  /** Beside a name. */
  private static final double AIR = 6;

  private record Dot(Houses.Member member, double x, double y, double r) {}

  private final ProgressTexts texts;
  private final Houses houses;
  private List<Dot> dots = List.of();

  HouseMap(ProgressTexts texts, Houses houses) {
    this.texts = texts;
    this.houses = houses;
  }

  /** Who is under the mouse, or null. */
  Houses.Member at(Point p) {
    if (p == null) return null;
    Dot nearest = null;
    double least = 13;
    for (Dot d : dots) {
      double away = Math.hypot(p.x - d.x, p.y - d.y);
      if (away < least) {
        least = away;
        nearest = d;
      }
    }
    return nearest == null ? null : nearest.member;
  }

  /** Where somebody is drawn, for tests. */
  Point place(String id) {
    for (Dot d : dots) {
      if (d.member.id().equals(id)) return new Point((int) Math.round(d.x), (int) Math.round(d.y));
    }
    return null;
  }

  /** Wind and Forest lie on top, Forest and Fire on the right. */
  private static boolean onTop(House house) {
    return house == House.WIND || house == House.FOREST;
  }

  private static boolean onRight(House house) {
    return house == House.FOREST || house == House.FIRE;
  }

  private static double[] spot(double reach, double height, double x, double y, double size) {
    double half = size / 2;
    double far = half - 16;
    double right = far * Math.tanh((height - reach) / Math.sqrt(2) / BEND);
    double up = far * Math.tanh((height + reach) / Math.sqrt(2) / BEND);
    return new double[] {x + half + right, y + half - up};
  }

  /**
   * @param chosen the house whose people stand out, or null
   * @param mouse where it points on the map, or null
   * @param me where the player's stone is just now, or null
   * @param way whether to draw where the player came from
   */
  void paint(
      Graphics2D g,
      double x,
      double y,
      double size,
      House chosen,
      Point mouse,
      Sorting.Stand me,
      boolean way) {
    ProgressStyle.card(g, x, y, size, size, ProgressStyle.CARD);
    Shape clip = g.getClip();
    g.clip(
        new RoundRectangle2D.Double(
            x, y, size, size, 2 * ProgressStyle.ARC, 2 * ProgressStyle.ARC));
    for (House house : House.values()) land(g, house, x, y, size, chosen);
    List<Rectangle2D> taken = new ArrayList<>();
    for (House house : House.values()) sign(g, house, x, y, size, taken);
    place(x, y, size, taken);
    for (Dot d : dots) {
      if (d.member.id().equals(houses.me())) continue;
      boolean out = chosen != null && d.member.house() != chosen;
      Color c = HouseCrest.colour(d.member.house());
      g.setColor(out ? new Color(c.getRed(), c.getGreen(), c.getBlue(), 60) : c);
      dot(g, d);
      if (!out) taken.add(new Rectangle2D.Double(d.x - d.r, d.y - d.r, 2 * d.r, 2 * d.r));
    }
    Houses.Member own = houses.member(houses.me());
    double[] stone = me == null ? null : spot(me.reach(), me.height(), x, y, size);
    if (stone != null) clear(stone, 12, taken.subList(0, 2 * House.values().length), x, y, size);
    if (own != null && stone != null) {
      if (way) way(g, own.sorting(), stone, x, y, size, taken);
      taken.add(new Rectangle2D.Double(stone[0] - 12, stone[1] - 12, 24, 24));
      name(g, texts.get("you"), true, stone[0], stone[1], 12, taken, x, y, size, true);
    }
    Houses.Member pointed = at(mouse);
    if (pointed != null && !pointed.id().equals(houses.me())) {
      Dot d = dots.stream().filter(e -> e.member == pointed).findFirst().orElseThrow();
      name(g, pointed.name(), true, d.x, d.y, d.r, taken, x, y, size, true);
    }
    int named = 0;
    for (Dot d : dots) {
      if (named++ >= NAMED) break;
      if (d.member == pointed || d.member.id().equals(houses.me())) continue;
      if (chosen != null && d.member.house() != chosen) continue;
      name(g, d.member.name(), false, d.x, d.y, d.r, taken, x, y, size, false);
    }
    if (stone != null) ProgressStyle.stone(g, stone[0], stone[1], 11, true);
    g.setClip(clip);
  }

  private void place(double x, double y, double size, List<Rectangle2D> signs) {
    List<Dot> all = new ArrayList<>();
    for (Houses.Member m : houses.members()) {
      double r = m.sorting().games() >= 100 ? 5.5 : 4;
      double[] at = spot(m.sorting().reach(), m.sorting().height(), x, y, size);
      clear(at, r + 4, signs, x, y, size);
      all.add(new Dot(m, at[0], at[1], r));
    }
    dots = all;
  }

  /** Whoever would stand on a crest or its words stands before it. */
  private static void clear(
      double[] at, double r, List<Rectangle2D> signs, double x, double y, double size) {
    while (signs.stream().anyMatch(s -> touches(s, at, r))) {
      at[0] += (x + size / 2 - at[0]) * 0.03;
      at[1] += (y + size / 2 - at[1]) * 0.03;
    }
  }

  /** Somebody's place, only a ring where another house fits as well. */
  private void dot(Graphics2D g, Dot d) {
    g.fill(new Ellipse2D.Double(d.x - d.r, d.y - d.r, 2 * d.r, 2 * d.r));
    if (!HouseCrest.isPale(houses, d.member)) return;
    double in = d.r - 1.8;
    g.setColor(ProgressStyle.CARD);
    g.fill(new Ellipse2D.Double(d.x - in, d.y - in, 2 * in, 2 * in));
  }

  private static boolean touches(Rectangle2D sign, double[] at, double r) {
    return sign.intersects(at[0] - r, at[1] - r, 2 * r, 2 * r);
  }

  /** The quarter of a house. */
  private static void land(
      Graphics2D g, House house, double x, double y, double size, House chosen) {
    double side = (size - SEAM) / 2;
    double tint = chosen == null ? 0.17 : chosen == house ? 0.3 : 0.07;
    g.setColor(StudyUi.mix(ProgressStyle.CARD, HouseCrest.colour(house), tint));
    g.fill(
        new Rectangle2D.Double(
            onRight(house) ? x + size - side : x, onTop(house) ? y : y + size - side, side, side));
  }

  /** The crest in the corner of its quarter, with what brings people there beside it. */
  private void sign(
      Graphics2D g, House house, double x, double y, double size, List<Rectangle2D> taken) {
    double tall = CREST * HouseCrest.TALL;
    boolean right = onRight(house);
    double left = right ? x + size - EDGE - CREST : x + EDGE;
    double top = onTop(house) ? y + EDGE : y + size - EDGE - tall;
    HouseCrest.paint(g, house, left, top, CREST);
    taken.add(new Rectangle2D.Double(left, top, CREST, tall));
    String words = texts.get(HouseCrest.key(house) + ".way");
    Color ink = HouseCrest.colour(house);
    int s = ProgressStyle.SMALL;
    double w = ProgressStyle.width(g, words, true, s);
    double at = right ? left - 10 - w : left + CREST + 10;
    double base = onTop(house) ? top + 18 : top + tall - 8;
    ProgressStyle.text(g, words, true, s, ink, at, base);
    taken.add(new Rectangle2D.Double(at, base - 15, w, 20));
  }

  /** The line from where the player stood with older games to where they stand now. */
  private static void way(
      Graphics2D g,
      Sorting own,
      double[] stone,
      double x,
      double y,
      double size,
      List<Rectangle2D> taken) {
    Path2D.Double line = new Path2D.Double();
    List<double[]> stands = new ArrayList<>();
    for (Sorting.Stand s : own.way()) stands.add(spot(s.reach(), s.height(), x, y, size));
    line.moveTo(stands.get(0)[0], stands.get(0)[1]);
    for (double[] s : stands) line.lineTo(s[0], s[1]);
    line.lineTo(stone[0], stone[1]);
    g.setColor(new Color(0x2A, 0x2A, 0x25, 120));
    g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(line);
    g.setColor(ProgressStyle.TEXT);
    for (double[] s : stands) g.fill(new Ellipse2D.Double(s[0] - 3.5, s[1] - 3.5, 7, 7));
    stands.add(stone);
    for (int i = 1; i < stands.size(); i++) {
      double[] a = stands.get(i - 1);
      double[] b = stands.get(i);
      int steps = 1 + (int) (Math.hypot(b[0] - a[0], b[1] - a[1]) / 6);
      for (int k = 0; k <= steps; k++) {
        double t = (double) k / steps;
        double at = a[0] + t * (b[0] - a[0]);
        taken.add(new Rectangle2D.Double(at - 2, a[1] + t * (b[1] - a[1]) - 2, 4, 4));
      }
    }
  }

  /**
   * Writes a name beside its dot where nothing else is, in the same quarter: over the border it
   * would be a name of the other house.
   *
   * @param always even over other things, on a plate of its own
   */
  private static void name(
      Graphics2D g,
      String name,
      boolean strong,
      double cx,
      double cy,
      double r,
      List<Rectangle2D> taken,
      double x,
      double y,
      double size,
      boolean always) {
    String shown = ProgressStyle.cut(g, name, strong, ProgressStyle.SMALL, 150);
    double w = ProgressStyle.width(g, shown, strong, ProgressStyle.SMALL);
    double h = 20;
    double[][] beside = {
      {cx + r + 7, cy - h / 2},
      {cx - r - 7 - w, cy - h / 2},
      {cx - w / 2, cy - r - 3 - h},
      {cx - w / 2, cy + r + 3}
    };
    double half = (size - SEAM) / 2;
    double left = cx < x + size / 2 ? x : x + size - half;
    double top = cy < y + size / 2 ? y : y + size - half;
    Rectangle2D quarter = new Rectangle2D.Double(left + 6, top + 3, half - 12, half - 6);
    Rectangle2D spot = null;
    for (double[] at : beside) {
      Rectangle2D here = new Rectangle2D.Double(at[0], at[1], w, h);
      if (!quarter.contains(here)) continue;
      if (spot == null && always) spot = here;
      if (isFree(here, taken)) {
        spot = here;
        break;
      }
    }
    if (spot == null && always) {
      double at = Math.max(x + 6, Math.min(x + size - 6 - w, cx - w / 2));
      double above = cy - r - 3 - h;
      spot = new Rectangle2D.Double(at, above < y + 4 ? cy + r + 3 : above, w, h);
    }
    if (spot == null) return;
    if (always && !isFree(spot, taken)) {
      g.setColor(ProgressStyle.CARD);
      g.fill(new RoundRectangle2D.Double(spot.getX() - 5, spot.getY() - 1, w + 10, h + 2, 10, 10));
    }
    taken.add(spot);
    ProgressStyle.text(
        g, shown, strong, ProgressStyle.SMALL, ProgressStyle.TEXT, spot.getX(), spot.getY() + 15.5);
  }

  private static boolean isFree(Rectangle2D here, List<Rectangle2D> taken) {
    for (Rectangle2D t : taken) {
      if (here.intersects(t.getX() - AIR, t.getY(), t.getWidth() + 2 * AIR, t.getHeight())) {
        return false;
      }
    }
    return true;
  }
}
