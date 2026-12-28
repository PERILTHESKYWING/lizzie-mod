package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleFunction;

/**
 * The body of the dragon: one straight picture of it, laid in thin slices along a curve. Places
 * along the curve are counted in thicknesses of the body, so a part far away is as long as one close
 * by and only looks shorter.
 */
final class DragonBody {
  /** A place the curve goes through, and how thick the body is there. */
  record Node(double x, double y, double thick) {}

  /** How the body looks: dry on the board, or lying in the river and paler far away. */
  enum Skin {
    DRY,
    WET,
    HAZE,
    FAR
  }

  /** One piece of the body for every {@link Skin}, one below the other. */
  private static final String PICTURE = "dragon-body";

  /** Slices of the picture this wide at least, in its own pixels. */
  private static final int SLICE = 4;

  /** The tail gets thin over this many thicknesses. */
  private static final double TAIL = 3.4;

  private static final Map<String, BufferedImage[]> CUT = new HashMap<>();

  private final double[] x;
  private final double[] y;
  private final double[] thick;
  private final double[] at;

  private DragonBody(double[] x, double[] y, double[] thick) {
    this.x = x;
    this.y = y;
    this.thick = thick;
    at = new double[x.length];
    for (int i = 1; i < x.length; i++) {
      double step = Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
      at[i] = at[i - 1] + step / Math.max(1, (thick[i] + thick[i - 1]) / 2);
    }
  }

  /** A smooth curve through all nodes. */
  static DragonBody along(List<Node> nodes) {
    List<double[]> points = new ArrayList<>();
    int last = nodes.size() - 1;
    for (int i = 0; i < last; i++) {
      Node a = nodes.get(Math.max(0, i - 1));
      Node b = nodes.get(i);
      Node c = nodes.get(i + 1);
      Node d = nodes.get(Math.min(last, i + 2));
      double way = Math.hypot(c.x() - b.x(), c.y() - b.y());
      int steps = Math.max(1, (int) Math.ceil(way / 3));
      for (int k = 0; k < steps; k++) {
        double t = k / (double) steps;
        points.add(
            new double[] {
              between(a.x(), b.x(), c.x(), d.x(), t),
              between(a.y(), b.y(), c.y(), d.y(), t),
              b.thick() + (c.thick() - b.thick()) * t
            });
      }
    }
    Node end = nodes.get(last);
    points.add(new double[] {end.x(), end.y(), end.thick()});
    double[][] lists = new double[3][points.size()];
    for (int i = 0; i < points.size(); i++) {
      for (int k = 0; k < 3; k++) lists[k][i] = points.get(i)[k];
    }
    return new DragonBody(lists[0], lists[1], lists[2]);
  }

  private static double between(double a, double b, double c, double d, double t) {
    double t2 = t * t;
    double t3 = t2 * t;
    return 0.5
        * (2 * b
            + (c - a) * t
            + (2 * a - 5 * b + 4 * c - d) * t2
            + (3 * b - a - 3 * c + d) * t3);
  }

  /** The length of the curve in thicknesses. */
  double length() {
    return at[at.length - 1];
  }

  /** The place on the curve nearest to a point. */
  double nearest(double px, double py, double from) {
    double best = Double.POSITIVE_INFINITY;
    double place = from;
    for (int i = 0; i < x.length; i++) {
      if (at[i] < from) continue;
      double way = Math.hypot(x[i] - px, y[i] - py);
      if (way < best) {
        best = way;
        place = at[i];
      }
    }
    return place;
  }

  /** The point at a place, the direction the curve has there, and the thickness: x, y, angle, t. */
  double[] point(double place) {
    double p = Math.max(0, Math.min(length(), place));
    int i = index(p);
    int next = Math.min(at.length - 1, i + 1);
    double span = at[next] - at[i];
    double t = span <= 0 ? 0 : (p - at[i]) / span;
    int back = Math.max(0, i - 3);
    int ahead = Math.min(at.length - 1, i + 4);
    return new double[] {
      x[i] + (x[next] - x[i]) * t,
      y[i] + (y[next] - y[i]) * t,
      Math.atan2(y[ahead] - y[back], x[ahead] - x[back]),
      thick[i] + (thick[next] - thick[i]) * t
    };
  }

  private int index(double place) {
    int low = 0;
    int high = at.length - 1;
    while (low < high) {
      int middle = (low + high + 1) >>> 1;
      if (at[middle] <= place) low = middle;
      else high = middle - 1;
    }
    return low;
  }

  /** How thick the body is, as a share, {@code tail} thicknesses from its tail's tip. */
  private static double share(double tail, double head) {
    double thin = Math.max(0, Math.min(1, tail / TAIL));
    double neck = Math.max(0, Math.min(1, head / 1.2));
    return (0.07 + 0.93 * Math.sin(thin * Math.PI / 2)) * (0.8 + 0.2 * neck);
  }

  /** The soft shadow of the part between two places, as high above the ground as {@code lift}. */
  void shadow(Graphics2D g, double tail, double head, double lift) {
    if (head <= tail) return;
    g.setColor(new Color(22, 26, 10, 15));
    double step = 0.13;
    for (double p = Math.max(0, tail + 0.2); p < Math.min(length(), head); p += step) {
      double[] here = point(p);
      double wide = here[3] * share(p - tail, head - p) * 1.04;
      g.fill(
          new Ellipse2D.Double(
              here[0] - wide / 2 + lift * 0.6, here[1] - wide / 2 + lift, wide, wide));
    }
  }

  /**
   * Draws the body between two places, the tail thin.
   *
   * @param origin the place its scales are counted from: the tail while it moves, a fixed place
   *     while it only gets shorter
   * @param skin how it looks at a place
   */
  void paint(
      Graphics2D g,
      BossArt art,
      double tail,
      double head,
      double origin,
      DoubleFunction<Skin> skin) {
    paint(g, art, tail, head, origin, skin, 0);
  }

  /** The same with a front that comes out of the water over {@code soft} thicknesses. */
  void paint(
      Graphics2D g,
      BossArt art,
      double tail,
      double head,
      double origin,
      DoubleFunction<Skin> skin,
      double soft) {
    Composite old = g.getComposite();
    double end = Math.min(length(), head);
    if (end <= tail) return;
    double p = Math.max(0, tail);
    double high = art.picture(PICTURE).getHeight() / (double) Skin.values().length;
    while (p < end) {
      double[] here = point(p);
      // Slices about three pixels long: thinner ones only cost time.
      int stride = SLICE;
      while (stride < 32 && stride * here[3] / high < 2.6) stride *= 2;
      BufferedImage[] cut = cut(art, skin.apply(p), stride);
      int count = cut.length;
      int piece = Math.floorMod((int) Math.round((p - origin) * high / stride), count);
      double scale = here[3] / high;
      double thin = share(p - tail, head - p);
      AffineTransform turned = AffineTransform.getTranslateInstance(here[0], here[1]);
      turned.rotate(here[2]);
      turned.scale(scale, scale * thin);
      turned.translate(-stride * 0.5, -high / 2);
      double seen = soft <= 0 ? 1 : Math.min(1, (head - p) / soft);
      if (seen < 1) {
        // Two slices lie over each other everywhere, so each of them is paler than they look.
        float pale = (float) (1 - Math.sqrt(1 - seen));
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, pale));
      }
      g.drawImage(cut[piece], turned, null);
      p += stride / high;
    }
    g.setComposite(old);
  }

  /** The picture in slices, each twice as wide as its step so that no gap opens in a bend. */
  private static synchronized BufferedImage[] cut(BossArt art, Skin skin, int stride) {
    return CUT.computeIfAbsent(
        skin + ":" + stride,
        key -> {
          BufferedImage picture = art.picture(PICTURE);
          int width = picture.getWidth();
          BufferedImage[] cut = new BufferedImage[width / stride];
          for (int i = 0; i < cut.length; i++) {
            cut[i] = slice(picture, i * stride, stride * 2, skin.ordinal());
          }
          return cut;
        });
  }

  private static BufferedImage slice(BufferedImage picture, int from, int wide, int row) {
    int width = picture.getWidth();
    int height = picture.getHeight() / Skin.values().length;
    BufferedImage slice = new BufferedImage(wide, height, BufferedImage.TYPE_INT_ARGB_PRE);
    Graphics2D g = slice.createGraphics();
    g.drawImage(picture, -from, -row * height, null);
    if (from + wide > width) g.drawImage(picture, width - from, -row * height, null);
    g.dispose();
    return slice;
  }
}
