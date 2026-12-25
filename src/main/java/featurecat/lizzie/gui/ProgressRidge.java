package featurecat.lizzie.gui;

import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.rating.SkillTrack;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The player's level as the nearest hill: the higher the ground, the stronger the play. The path
 * along its top is the level itself, nothing is added to it; the path ends at today and the hill is
 * lost in the mist beyond, for nothing is known of the days after. The heights are named with
 * levels as they are written everywhere else ("2.0 kyu", "1.0 dan"), so a level can be read off the
 * picture. Every game won is a pine on the slope, a taller one for a better game.
 */
final class ProgressRidge {
  /** Room beyond today, for the names of the heights. */
  static final int AHEAD = 92;

  /** Ranks the picture shows at least: less would make hills out of doubt. */
  private static final double SPAN = 1.3;

  /** How far beyond the path the ground is still seen before it is lost in the mist. */
  private static final double MIST = 60;

  /** On a hill as narrow as a phone's the pines keep below the path. */
  private static final double NARROW = 520;

  private static final Color PATH = new Color(0xF6, 0xC6, 0x55);

  private record Node(double day, double level, double sd, int game) {}

  private final List<Node> nodes = new ArrayList<>();
  private final double from;
  private final double to;
  final double low;
  final double high;
  private BufferedImage ink;
  private String inkKey = "";
  private Map<Integer, Double> won = Map.of();

  /**
   * @param from the first day shown
   * @param to the last one, normally today
   */
  ProgressRidge(SkillTrack track, LocalDate from, LocalDate to) {
    this.from = from.toEpochDay();
    this.to = Math.max(this.from + 1, to.toEpochDay() + 1);
    SkillTrack.Point before = null;
    List<SkillTrack.Point> in = new ArrayList<>();
    for (SkillTrack.Point p : track.points()) {
      if (p.day() < this.from) before = p;
      else if (p.day() <= to.toEpochDay()) in.add(p);
    }
    if (before != null)
      nodes.add(new Node(this.from, before.hindsight(), before.hindsightSd(), -1));
    for (int i = 0; i < in.size(); ) {
      int end = i;
      while (end < in.size() && in.get(end).day() == in.get(i).day()) end++;
      // the games of one day share it evenly
      for (int k = i; k < end; k++) {
        SkillTrack.Point p = in.get(k);
        nodes.add(
            new Node(
                p.day() + (k - i + 1) / (double) (end - i + 1),
                p.hindsight(),
                p.hindsightSd(),
                p.gameId()));
      }
      i = end;
    }
    if (nodes.isEmpty()) {
      SkillTrack.Point p = track.points().get(0);
      nodes.add(new Node(this.from, p.hindsight(), p.hindsightSd(), -1));
    }
    Node first = nodes.get(0);
    if (first.day > this.from) nodes.add(0, new Node(this.from, first.level, first.sd, -1));
    Node last = nodes.get(nodes.size() - 1);
    if (last.day < this.to) nodes.add(new Node(this.to, last.level, last.sd, -1));
    double lo = Double.POSITIVE_INFINITY;
    double hi = Double.NEGATIVE_INFINITY;
    for (Node n : nodes) {
      lo = Math.min(lo, n.level);
      hi = Math.max(hi, n.level);
    }
    double pad = Math.max(0.3, (SPAN - (hi - lo)) / 2);
    low = lo - pad;
    // the next grade is always in sight, but for the last
    double next = Math.floor(last.level) + 1;
    high = Math.max(hi + pad * 0.6, next <= 11 ? next + 0.06 : 0);
  }

  /**
   * Plants the pines.
   *
   * @param games the games won, with how good each was from 0 to 1
   */
  ProgressRidge pines(Map<Integer, Double> games) {
    won = games;
    return this;
  }

  /** The games won since {@code from}, as {@link #pines} wants them. */
  static Map<Integer, Double> won(List<MyGame> games) {
    Map<Integer, Double> best = new HashMap<>();
    for (MyGame m : games) {
      if (m.won()) best.put(m.id(), Math.max(0, Math.min(1, (m.points() - 800) / 2500.0)));
    }
    return best;
  }

  /** The first day shown. */
  LocalDate start() {
    return LocalDate.ofEpochDay((long) from);
  }

  double first() {
    return nodes.get(0).level;
  }

  double last() {
    return nodes.get(nodes.size() - 1).level;
  }

  /** The level at a moment, on a smooth curve that never overshoots a game. */
  private double at(double day) {
    int i = 0;
    while (i < nodes.size() - 2 && nodes.get(i + 1).day <= day) i++;
    Node a = nodes.get(i);
    Node b = nodes.get(i + 1);
    double h = b.day - a.day;
    if (h <= 0) return b.level;
    double t = Math.max(0, Math.min(1, (day - a.day) / h));
    double slope = (b.level - a.level) / h;
    double ma = tangent(i, slope);
    double mb = tangent(i + 1, slope);
    double t2 = t * t;
    double t3 = t2 * t;
    return a.level * (2 * t3 - 3 * t2 + 1)
        + h * ma * (t3 - 2 * t2 + t)
        + b.level * (3 * t2 - 2 * t3)
        + h * mb * (t3 - t2);
  }

  private double tangent(int i, double slope) {
    if (i == 0 || i == nodes.size() - 1) return 0;
    Node p = nodes.get(i - 1);
    Node n = nodes.get(i);
    Node q = nodes.get(i + 1);
    double h1 = n.day - p.day;
    double h2 = q.day - n.day;
    double s1 = (n.level - p.level) / h1;
    double s2 = (q.level - n.level) / h2;
    if (!(s1 * s2 > 0)) return 0;
    double w1 = 2 * h2 + h1;
    double w2 = h2 + 2 * h1;
    return (w1 + w2) / (w1 / s1 + w2 / s2);
  }

  /**
   * @param area where the scene stands; the ridge fills it down to its foot
   * @param top the height of {@link #high}
   * @param bottom the height of {@link #low}
   * @param drawn how much of the ridge has been climbed, from 0 to 1
   * @param mouse the mouse, or null
   * @return the game under the mouse, or -1
   */
  int paint(
      Graphics2D g,
      ProgressTexts texts,
      Rectangle2D area,
      double top,
      double bottom,
      double drawn,
      Point mouse) {
    double right = area.getMaxX() - AHEAD;
    double perDay = (right - area.getX()) / (to - from);
    for (int d = (int) Math.ceil(low); d <= high; d++) {
      double y = y(d, top, bottom);
      g.setColor(StudyUi.alpha(ProgressStyle.TEXT, 0.13));
      g.setStroke(new BasicStroke(1f));
      g.draw(new Line2D.Double(area.getX(), y, area.getMaxX(), y));
    }
    paintInk(g, area, top, bottom, right, perDay, drawn);
    Path2D.Double line = new Path2D.Double();
    double end = area.getX() + (right - area.getX()) * drawn;
    for (double x = area.getX(); x < end + 1; x += 2) {
      double at = Math.min(x, end);
      double y = y(at(from + (at - area.getX()) / perDay), top, bottom);
      if (x == area.getX()) line.moveTo(at, y);
      else line.lineTo(at, y);
    }
    g.setStroke(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.setColor(PATH);
    g.draw(line);
    paintPines(g, area, top, bottom, perDay, drawn);
    // the heights are named in the sky past today, where no line crosses the names
    for (int d = (int) Math.ceil(low); d <= high; d++) {
      ProgressStyle.right(
          g,
          texts.level(d),
          false,
          ProgressStyle.SMALL,
          ProgressStyle.TEXT,
          area.getMaxX() - 16,
          y(d, top, bottom) - 7);
    }
    double sy = y(at(from + (end - area.getX()) / perDay), top, bottom);
    int under = -1;
    if (mouse != null
        && drawn >= 1
        && area.contains(mouse)
        && mouse.x <= right + 12
        && mouse.y > top - 60) {
      Node best = null;
      for (Node n : nodes) {
        if (n.game < 0) continue;
        double dx = Math.abs(area.getX() + (n.day - from) * perDay - mouse.x);
        if (best == null || dx < Math.abs(area.getX() + (best.day - from) * perDay - mouse.x))
          best = n;
      }
      if (best != null) {
        under = best.game;
        end = area.getX() + (best.day - from) * perDay;
        sy = y(best.level, top, bottom);
        g.setColor(StudyUi.alpha(PATH, 0.9));
        g.setStroke(new BasicStroke(1.6f));
        g.draw(new Line2D.Double(end, sy, end, area.getMaxY()));
        String number = ProgressTexts.number(best.level);
        ProgressStyle.centred(
            g, number, true, 30, ProgressStyle.TEXT, Math.max(area.getX() + 40, end), sy - 22);
      }
    }
    // the player: a stone where the path has got to
    ProgressStyle.stone(g, end, sy, 12, true);
    return under;
  }

  double y(double level, double top, double bottom) {
    return bottom - (level - low) / (high - low) * (bottom - top);
  }

  private void paintInk(
      Graphics2D g,
      Rectangle2D area,
      double top,
      double bottom,
      double right,
      double perDay,
      double drawn) {
    double scale = Math.max(1, g.getTransform().getScaleX());
    int w = (int) Math.ceil(area.getWidth() * scale);
    int h = (int) Math.ceil(area.getHeight() * scale);
    String key = w + "x" + h + ":" + top + ":" + bottom;
    if (ink == null || !key.equals(inkKey)) {
      ink = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
      inkKey = key;
      int[] column = new int[h];
      Color c = ProgressStyle.HILL;
      for (int x = 0; x < w; x++) {
        double day = from + x / scale / perDay;
        double level = at(day);
        double yTop = (y(level, top, bottom) - area.getY()) * scale;
        double depth = 190 * scale;
        for (int y = 0; y < h; y++) {
          double below = y - yTop;
          double a = 0;
          if (below > 0) {
            double edge = Math.min(1, below);
            double t = Math.min(1, below / depth);
            // it stays dark enough at its foot for the white dates
            a = edge * (0.97 - 0.30 * t * t * (3 - 2 * t));
          }
          int alpha = (int) Math.round(255 * a);
          column[y] =
              alpha << 24
                  | c.getRed() * alpha / 255 << 16
                  | c.getGreen() * alpha / 255 << 8
                  | c.getBlue() * alpha / 255;
        }
        ink.getRaster().setDataElements(x, 0, 1, h, column);
      }
    }
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    // on a whole pixel, or the slices of the mist would show their edges
    double end = Math.round((right - area.getX()) * drawn * scale) / scale;
    strip(g, area, scale, 0, end);
    Composite before = g.getComposite();
    double step = 2 / scale;
    for (double x = 0; x < MIST; x += step) {
      double t = x / MIST;
      g.setComposite(
          AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (1 - t * t * (3 - 2 * t))));
      strip(g, area, scale, end + x, step);
    }
    g.setComposite(before);
  }

  /** The pines, those further down the slope in front of the others. */
  private void paintPines(
      Graphics2D g, Rectangle2D area, double top, double bottom, double perDay, double drawn) {
    if (won.isEmpty()) return;
    record Pine(double x, double foot, double h, double tone) {}
    List<Pine> pines = new ArrayList<>();
    double right = area.getX() + (area.getWidth() - AHEAD) * drawn;
    boolean narrow = area.getWidth() < NARROW;
    for (Node n : nodes) {
      Double how = won.get(n.game);
      if (how == null) continue;
      int seed = n.game * 0x9E3779B1;
      double deep = (seed >>> 8 & 0xff) / 255.0;
      double x = area.getX() + (n.day - from) * perDay + ((seed >>> 16 & 0xff) / 255.0 - 0.5) * 14;
      if (x < area.getX() + 8 || x > area.getMaxX() - AHEAD - 20) continue;
      // they come up behind the path as it is walked
      double grown = StudyMotion.settle(Math.max(0, Math.min(1, (right - x) / 60)));
      if (grown <= 0) continue;
      double h = (17 + 13 * how) * (1 + 0.45 * deep) * grown;
      double foot = y(at(from + (x - area.getX()) / perDay), top, bottom);
      // where they stand close together they would hide the path
      foot += narrow ? h + 3 + 34 * deep * deep : 5 + 62 * deep * deep;
      // nor may they stand on the dates at its foot
      if (narrow) foot = Math.min(foot, area.getMaxY() - 36);
      pines.add(new Pine(x, foot, h, (seed >>> 24 & 0xff) / 255.0));
    }
    pines.sort(java.util.Comparator.comparingDouble(Pine::foot));
    for (Pine p : pines) ProgressArt.pine(g, p.x, p.foot, p.h, p.tone);
  }

  private void strip(Graphics2D g, Rectangle2D area, double scale, double x, double w) {
    if (w <= 0) return;
    Shape clip = g.getClip();
    g.clip(new Rectangle2D.Double(area.getX() + x, area.getY(), w, area.getHeight()));
    AffineTransform at = AffineTransform.getTranslateInstance(area.getX(), area.getY());
    at.scale(1 / scale, 1 / scale);
    g.drawImage(ink, at, null);
    g.setClip(clip);
  }
}
