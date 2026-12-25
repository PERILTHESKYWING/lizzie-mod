package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

/**
 * A graph over time: lines with what is known about their doubt, or bars, on quiet lines that name
 * the heights. It is drawn from left to right, and says what lies under the mouse.
 */
final class ProgressChart {
  /**
   * One value.
   *
   * @param day days since 1970, with a fraction for several on one day
   * @param doubt how far it can be off either way, 0 for none
   * @param dot a value of its own beside the line, NaN for none
   * @param words what is said about it under the mouse
   * @param game the game it belongs to, or -1
   */
  record Spot(double day, double value, double doubt, double dot, List<String> words, int game) {}

  /**
   * A line, its colour, and the name written at its end, or "".
   *
   * @param faint whether it is only a mark at a height, not a course
   */
  record Line(List<Spot> spots, Color colour, String name, boolean faint) {
    Line(List<Spot> spots, Color colour, String name) {
      this(spots, colour, name, false);
    }
  }

  /** A bar with its parts from the ground up. */
  record Bar(LocalDate from, LocalDate to, double[] parts, List<String> words) {}

  /** A day that is marked, with what it is. */
  record Mark(LocalDate day, String words) {}

  private static final int LEFT = 74;
  private static final int RIGHT = 20;
  private static final int BELOW = 34;

  private final ProgressTexts texts;
  private final LocalDate from;
  private final LocalDate to;
  private List<Line> lines = List.of();
  private List<Bar> bars = List.of();
  private Color[] colours = {ProgressStyle.JADE};
  private Mark mark;
  private DoubleFunction<String> height = v -> Long.toString(Math.round(v));
  private double step = Double.NaN;
  private boolean ground;

  ProgressChart(ProgressTexts texts, LocalDate from, LocalDate to) {
    this.texts = texts;
    this.from = from;
    this.to = to.isAfter(from) ? to : from.plusDays(1);
  }

  ProgressChart lines(List<Line> lines) {
    this.lines = List.copyOf(lines);
    return this;
  }

  /** Bars, which always stand on zero. */
  ProgressChart bars(List<Bar> bars, Color... colours) {
    this.bars = List.copyOf(bars);
    this.colours = colours;
    ground = true;
    return this;
  }

  ProgressChart mark(Mark mark) {
    this.mark = mark;
    return this;
  }

  /** How a height is written; {@code step} is the least distance between two of them. */
  ProgressChart heights(DoubleFunction<String> height, double step) {
    this.height = height;
    this.step = step;
    return this;
  }

  boolean empty() {
    return bars.stream().allMatch(b -> sum(b) == 0)
        && lines.stream().allMatch(l -> l.spots.isEmpty());
  }

  private static double sum(Bar b) {
    double sum = 0;
    for (double p : b.parts) sum += p;
    return sum;
  }

  /**
   * @param drawn how much of it is there, from 0 to 1
   * @return the game under the mouse, or -1
   */
  int paint(Graphics2D g, double x, double y, double w, double h, double drawn, Point mouse) {
    double low = ground ? 0 : Double.POSITIVE_INFINITY;
    double high = ground ? 0 : Double.NEGATIVE_INFINITY;
    for (Line l : lines) {
      for (Spot s : l.spots) {
        low = Math.min(low, s.value - s.doubt);
        high = Math.max(high, s.value + s.doubt);
      }
    }
    for (Bar b : bars) high = Math.max(high, sum(b));
    if (!(high >= low)) return -1;
    double least = Double.isNaN(step) ? 1e-9 : step;
    double pitch = pitch((high - low) / 4, least);
    double foot = ground ? 0 : Math.floor(low / pitch) * pitch;
    double top = Math.max(foot + 2 * pitch, Math.ceil(high / pitch - 1e-9) * pitch);
    double left = x + LEFT;
    double right = x + w - RIGHT - names(g);
    double base = y + h - BELOW;
    double tall = base - y - 10;
    double perUnit = tall / (top - foot);
    for (double v = foot; v <= top + pitch / 100; v += pitch) {
      double ly = base - (v - foot) * perUnit;
      g.setColor(v == foot ? ProgressStyle.LIP : ProgressStyle.TRACK);
      g.setStroke(new BasicStroke(1.4f));
      g.draw(new Line2D.Double(left, ly, right, ly));
      ProgressStyle.right(
          g, height.apply(v), false, ProgressStyle.SMALL, ProgressStyle.MUTED, left - 12, ly + 5.5);
    }
    double days = ChronoUnit.DAYS.between(from, to) + 1;
    double perDay = (right - left) / days;
    double first = from.toEpochDay();
    days(g, left, right, base, perDay);
    if (mark != null && !mark.day.isBefore(from) && !mark.day.isAfter(to)) {
      double mx = left + (mark.day.toEpochDay() - first) * perDay;
      g.setColor(ProgressStyle.GOLD);
      g.setStroke(
          new BasicStroke(
              2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] {2, 7}, 0));
      g.draw(new Line2D.Double(mx, y + 4, mx, base));
      double mw = ProgressStyle.width(g, mark.words, true, ProgressStyle.SMALL);
      boolean before = mx + 10 + mw > right;
      ProgressStyle.text(
          g,
          mark.words,
          true,
          ProgressStyle.SMALL,
          ProgressStyle.HONEY,
          before ? mx - 10 - mw : mx + 10,
          y + 14);
    }
    Rectangle2D plot = new Rectangle2D.Double(left - 4, y - 8, right - left + 8, base - y + 9);
    int under = -1;
    List<String> words = List.of();
    double wx = 0;
    double wy = 0;
    boolean pointed = mouse != null && drawn >= 1 && plot.contains(mouse);
    for (Bar b : bars) {
      double bx = left + Math.max(0, b.from.toEpochDay() - first) * perDay;
      double bend = Math.min(right, left + (b.to.toEpochDay() - first + 1) * perDay);
      double gap = Math.min(6, (bend - bx) * 0.2);
      boolean over = pointed && mouse.x >= bx && mouse.x < bend;
      double at = base;
      double share = StudyMotion.settle(Math.min(1, drawn));
      double whole = sum(b) * perUnit * share;
      if (whole > 0) {
        Shape clip = g.getClip();
        g.clip(
            new RoundRectangle2D.Double(
                bx + gap / 2, base - whole, Math.max(2, bend - bx - gap), whole + 8, 7, 7));
        g.clip(new Rectangle2D.Double(bx, y - 10, bend - bx, base - y + 10));
        for (int i = 0; i < b.parts.length; i++) {
          double ph = b.parts[i] * perUnit * share;
          if (ph <= 0) continue;
          Color c = colours[Math.min(i, colours.length - 1)];
          g.setColor(over ? StudyUi.mix(c, Color.BLACK, 0.12) : c);
          g.fill(new Rectangle2D.Double(bx, at - ph, bend - bx, ph + 0.5));
          at -= ph;
        }
        g.setClip(clip);
      }
      if (over && !b.words.isEmpty()) {
        words = b.words;
        wx = (bx + bend) / 2;
        wy = base - whole;
      }
    }
    Shape clip = g.getClip();
    g.clip(new Rectangle2D.Double(left - 14, y - 20, (right - left + 28) * drawn, h + 40));
    for (Line l : lines) line(g, l, left, y, base, first, perDay, foot, perUnit);
    g.setClip(clip);
    double free = Double.NEGATIVE_INFINITY;
    List<Line> ends = new ArrayList<>(lines);
    ends.removeIf(l -> l.spots.isEmpty() || l.name.isEmpty());
    ends.sort(
        java.util.Comparator.comparingDouble((Line l) -> -l.spots.get(l.spots.size() - 1).value));
    for (Line l : ends) {
      Spot s = l.spots.get(l.spots.size() - 1);
      double ly = Math.max(free + 22, base - (s.value - foot) * perUnit + 6);
      ProgressStyle.fitted(
          g, l.name, true, ProgressStyle.BODY, l.colour, right + 12, ly, x + w - right - 12);
      free = ly;
    }
    if (pointed) {
      Spot best = null;
      Line of = null;
      double near = 40;
      for (Line l : lines) {
        for (Spot s : l.spots) {
          double sx = left + (s.day - first) * perDay;
          double sy = base - (s.value - foot) * perUnit;
          double d = Math.abs(sx - mouse.x) + Math.abs(sy - mouse.y) * (lines.size() > 1 ? 0.5 : 0);
          if (d < near) {
            near = d;
            best = s;
            of = l;
          }
        }
      }
      if (best != null) {
        words = best.words;
        under = best.game;
        wx = left + (best.day - first) * perDay;
        wy = base - (best.value - foot) * perUnit;
        g.setColor(ProgressStyle.CARD);
        g.fill(new Ellipse2D.Double(wx - 8, wy - 8, 16, 16));
        g.setColor(of.colour);
        g.fill(new Ellipse2D.Double(wx - 5.5, wy - 5.5, 11, 11));
      }
    }
    if (!words.isEmpty()) note(g, words, wx, wy, x, x + w, y);
    return under;
  }

  /** Room at the right for the names of the lines. */
  private double names(Graphics2D g) {
    double most = 0;
    for (Line l : lines) {
      if (!l.name.isEmpty()) {
        most = Math.max(most, ProgressStyle.width(g, l.name, true, ProgressStyle.BODY));
      }
    }
    return most == 0 ? 0 : Math.min(150, most + 14);
  }

  private void line(
      Graphics2D g,
      Line l,
      double left,
      double ceiling,
      double base,
      double first,
      double perDay,
      double foot,
      double perUnit) {
    if (l.spots.isEmpty()) return;
    Path2D.Double path = new Path2D.Double();
    Path2D.Double band = new Path2D.Double();
    boolean doubt = false;
    for (int i = 0; i < l.spots.size(); i++) {
      Spot s = l.spots.get(i);
      double sx = left + (s.day - first) * perDay;
      double sy = base - (s.value - foot) * perUnit;
      if (i == 0) path.moveTo(sx, sy);
      else path.lineTo(sx, sy);
      if (i == 0) band.moveTo(sx, sy - s.doubt * perUnit);
      else band.lineTo(sx, sy - s.doubt * perUnit);
      doubt |= s.doubt > 0;
    }
    if (doubt) {
      for (int i = l.spots.size() - 1; i >= 0; i--) {
        Spot s = l.spots.get(i);
        band.lineTo(left + (s.day - first) * perDay, base - (s.value - s.doubt - foot) * perUnit);
      }
      band.closePath();
      g.setColor(StudyUi.alpha(l.colour, 0.16));
      g.fill(band);
    }
    g.setColor(StudyUi.alpha(l.colour, 0.38));
    for (Spot s : l.spots) {
      double sx = left + (s.day - first) * perDay;
      double sy = base - (s.dot - foot) * perUnit;
      // a game far away from the line would only press the line flat
      if (!(sy >= ceiling && sy <= base)) continue;
      g.fill(new Ellipse2D.Double(sx - 3.2, sy - 3.2, 6.4, 6.4));
    }
    g.setColor(l.colour);
    g.setStroke(
        l.faint
            ? new BasicStroke(
                2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] {7, 9}, 0)
            : new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    if (l.spots.size() > 1) {
      g.draw(path);
    } else {
      Spot s = l.spots.get(0);
      double sx = left + (s.day - first) * perDay;
      g.fill(new Ellipse2D.Double(sx - 4.5, base - (s.value - foot) * perUnit - 4.5, 9, 9));
    }
  }

  /** The days under the graph, as many as there is room for. */
  private void days(Graphics2D g, double left, double right, double base, double perDay) {
    long span = ChronoUnit.DAYS.between(from, to) + 1;
    int marks = (int) Math.max(2, Math.min(6, (right - left) / 130));
    double each = span / (double) marks;
    boolean years = from.getYear() != to.getYear();
    double free = Double.NEGATIVE_INFINITY;
    for (int i = 0; i <= marks; i++) {
      LocalDate day = from.plusDays(Math.min(span - 1, Math.round(i * each)));
      String words =
          i == marks
              ? texts.get("today")
              : years && span > 300 ? texts.month(java.time.YearMonth.from(day)) : texts.day(day);
      double tw = ProgressStyle.width(g, words, false, ProgressStyle.SMALL);
      double tx = left + (day.toEpochDay() - from.toEpochDay()) * perDay;
      tx = i == 0 ? left : Math.min(right - tw, tx - tw / 2);
      if (tx < free + 18) {
        if (i < marks) continue;
        break;
      }
      ProgressStyle.text(g, words, false, ProgressStyle.SMALL, ProgressStyle.MUTED, tx, base + 25);
      free = tx + tw;
    }
  }

  /** What lies under the mouse, on a slip of paper beside it. */
  static void note(
      Graphics2D g, List<String> words, double x, double y, double left, double right, double top) {
    double w = 0;
    for (int i = 0; i < words.size(); i++) {
      w = Math.max(w, ProgressStyle.width(g, words.get(i), i == 0, ProgressStyle.BODY));
    }
    w = Math.min(w + 32, right - left - 20);
    double h = 18 + words.size() * 25;
    double nx = Math.max(left + 6, Math.min(right - w - 6, x - w / 2));
    double ny = y - h - 16;
    if (ny < top - 30) {
      ny = Math.max(top - 30, Math.min(y - h / 2, top + 60));
      nx = x + 18 + w <= right ? x + 18 : x - w - 18;
    }
    g.setColor(new Color(0x3A, 0x2C, 0x12, 50));
    g.fill(new RoundRectangle2D.Double(nx + 1, ny + 5, w, h, 18, 18));
    g.setColor(ProgressStyle.TEXT);
    g.fill(new RoundRectangle2D.Double(nx, ny, w, h, 18, 18));
    for (int i = 0; i < words.size(); i++) {
      ProgressStyle.fitted(
          g,
          words.get(i),
          i == 0,
          ProgressStyle.BODY,
          i == 0 ? Color.WHITE : new Color(0xDC, 0xD8, 0xCA),
          nx + 16,
          ny + 27 + i * 25,
          w - 28);
    }
  }

  /** A round step of 1, 2 or 5 times a power of ten that is at least so long. */
  static double pitch(double atLeast, double least) {
    double want = Math.max(atLeast, least);
    double power = Math.pow(10, Math.floor(Math.log10(want)));
    for (double f : new double[] {1, 2, 5, 10}) {
      if (f * power >= want - 1e-12) return f * power;
    }
    return 10 * power;
  }
}
