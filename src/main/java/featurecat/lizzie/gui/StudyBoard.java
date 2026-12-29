package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * What the study tools draw on the main board: areas, sizes and lines played out stone by stone. It
 * lies over the board without taking the mouse, so the board itself is never redrawn for it, and
 * runs a timer only while something comes in.
 */
final class StudyBoard extends JComponent {
  /**
   * Where the board's lines are in this component.
   *
   * @param left the first line's x
   * @param top the first line's y
   * @param across the gap between two vertical lines
   * @param down the gap between two horizontal lines
   */
  record Grid(double left, double top, double across, double down, int columns) {
    double x(int point) {
      return left + (point % columns) * across;
    }

    double y(int point) {
      return top + (point / columns) * down;
    }

    double square() {
      return Math.min(across, down);
    }

    /** The same lines seen from a component whose corner is further left and higher. */
    Grid moved(double right, double lower) {
      return new Grid(left + right, top + lower, across, down, columns);
    }

    /** A circle around a point, {@code size} squares wide. */
    Ellipse2D circle(int point, double size) {
      double wide = size * square();
      return new Ellipse2D.Double(x(point) - wide / 2, y(point) - wide / 2, wide, wide);
    }
  }

  /** The picture of a stone of the board's theme at a size in pixels, or null for a plain one. */
  interface Stones {
    BufferedImage stone(boolean black, int size);
  }

  /**
   * Something that comes in {@code at} milliseconds after the start, within {@code millis}.
   *
   * @param under it lies on the wood, below every stone that is drawn
   */
  private record Piece(int at, int millis, boolean under, Painter painter) {}

  private interface Painter {
    /**
     * @param t how far the piece has come in, from 0 to 1
     */
    void paint(Graphics2D g, Grid grid, double t);
  }

  private final Supplier<Grid> grid;
  private final Stones stones;
  private IntPredicate occupied = point -> false;
  private Supplier<Rectangle> board = () -> null;
  private final StudyMotion motion = new StudyMotion();
  private final List<Piece> pieces = new ArrayList<>();
  private final Set<Integer> tagged = new HashSet<>();
  private double now;
  private int base;
  private int end;
  private double fade = 1;

  StudyBoard(Supplier<Grid> grid, Stones stones) {
    this.grid = grid;
    this.stones = stones;
    setVisible(false);
  }

  /**
   * @param occupied whether there is a stone on a point of the board below
   */
  StudyBoard over(IntPredicate occupied) {
    this.occupied = occupied;
    return this;
  }

  /**
   * @param board where the board below is now, in the parent's pixels, or null when unknown
   */
  StudyBoard at(Supplier<Rectangle> board) {
    this.board = board;
    return this;
  }

  @Override
  public boolean contains(int x, int y) {
    return false;
  }

  boolean isEmpty() {
    return pieces.isEmpty();
  }

  int count() {
    return pieces.size();
  }

  /** Takes everything off the board. */
  StudyBoard clear() {
    motion.stop();
    pieces.clear();
    tagged.clear();
    base = 0;
    end = 0;
    now = 0;
    fade = 1;
    setVisible(false);
    return this;
  }

  /** Lets what is added from here on come in after everything there is. */
  StudyBoard more() {
    base = end;
    return this;
  }

  // What can be drawn. Every call adds a piece; play() starts them.

  /**
   * An area, as a flat wash over its points with an edge that shows on any wood. The stones in it
   * keep their colour and get a small square, the way a score is marked.
   */
  StudyBoard area(Collection<Integer> points, Color color, int at) {
    List<Integer> all = List.copyOf(points);
    List<Integer> held = all.stream().filter(occupied::test).toList();
    return add(
        at,
        260,
        true,
        (g, grid, t) -> {
          double across = grid.across();
          double down = grid.down();
          Shape area =
              StudyOutline.of(
                  all, grid.columns(), grid.x(0) - across / 2, grid.y(0) - down / 2, across, down);
          Shape clip = g.getClip();
          Area around = new Area(new Rectangle(0, 0, getWidth(), getHeight()));
          for (int point : held) around.subtract(new Area(grid.circle(point, 0.97)));
          g.clip(around);
          g.setColor(StudyUi.alpha(color, 0.36 * t));
          g.fill(area);
          g.setColor(StudyUi.alpha(StudyUi.mix(color, Color.BLACK, 0.45), 0.8 * t));
          g.setStroke(new BasicStroke((float) Math.max(1.4, grid.square() * 0.045)));
          g.draw(area);
          g.setClip(clip);
          g.setColor(StudyUi.alpha(color, t));
          double side = grid.square() * 0.3;
          for (int point : held) {
            g.fill(
                new Rectangle2D.Double(
                    grid.x(point) - side / 2, grid.y(point) - side / 2, side, side));
          }
        });
  }

  /** A line around some stones, to say which ones are meant for as long as it stays. */
  StudyBoard outline(Collection<Integer> points, Color color, int at) {
    List<Integer> all = List.copyOf(points);
    return add(
        at,
        300,
        (g, grid, t) -> {
          double across = grid.across();
          double down = grid.down();
          g.setColor(StudyUi.alpha(color, t));
          g.setStroke(new BasicStroke((float) Math.max(2, grid.square() * 0.08)));
          g.draw(
              StudyOutline.of(
                  all, grid.columns(), grid.x(0) - across / 2, grid.y(0) - down / 2, across, down));
        });
  }

  /** Whether any plate has a stone or a plate beside it; all are the same size then. */
  private boolean isTight(int columns) {
    for (int point : tagged) {
      int column = point % columns;
      if (column > 0 && isTaken(point - 1) || column < columns - 1 && isTaken(point + 1)) {
        return true;
      }
    }
    return false;
  }

  private boolean isTaken(int point) {
    return occupied.test(point) || tagged.contains(point);
  }

  /**
   * A word or number on a small plate at a point. The plates stay inside their squares, in smaller
   * letters where they must, when there is a stone or another plate beside one of them.
   */
  StudyBoard tag(int point, String text, Color plate, Color ink, int at) {
    tagged.add(point);
    return add(
        at,
        200,
        (g, grid, t) -> {
          double square = grid.square();
          int size = (int) Math.round(Math.max(13, square * 0.66));
          g.setFont(StudyUi.font(text, true, size));
          FontMetrics metrics = g.getFontMetrics();
          double height = Math.max(18, square * 0.94);
          double width = Math.max(height, metrics.stringWidth(text) + square * 0.44);
          if (width > height && isTight(grid.columns())) {
            width = height;
            while (size > 9 && metrics.stringWidth(text) > height * 0.86) {
              g.setFont(StudyUi.font(text, true, --size));
              metrics = g.getFontMetrics();
            }
          }
          double scale = 0.7 + 0.3 * StudyMotion.settle(t);
          Graphics2D plateGraphics = (Graphics2D) g.create();
          plateGraphics.translate(grid.x(point), grid.y(point));
          plateGraphics.scale(scale, scale);
          plateGraphics.setColor(StudyUi.alpha(plate, t));
          plateGraphics.fill(
              new RoundRectangle2D.Double(
                  -width / 2, -height / 2, width, height, height * 0.36, height * 0.36));
          plateGraphics.setColor(StudyUi.alpha(ink, t));
          plateGraphics.drawString(
              text, -metrics.stringWidth(text) / 2f, StudyUi.baseline(metrics, 0));
          plateGraphics.dispose();
        });
  }

  /** A small square on each point, as programs mark territory. */
  StudyBoard squares(Collection<Integer> points, Color color, int at) {
    List<Integer> all = List.copyOf(points);
    return add(
        at,
        320,
        (g, grid, t) -> {
          double side = grid.square() * 0.34 * StudyMotion.settle(t);
          g.setColor(StudyUi.alpha(color, 0.9 * t));
          for (int point : all) {
            g.fill(
                new java.awt.geom.Rectangle2D.Double(
                    grid.x(point) - side / 2, grid.y(point) - side / 2, side, side));
          }
        });
  }

  /** A triangle on each stone at {@code points}, as in books, to say which ones are meant. */
  StudyBoard triangles(Collection<Integer> points, boolean onBlack, int at) {
    List<Integer> all = List.copyOf(points);
    return add(
        at,
        200,
        (g, grid, t) -> {
          double radius = grid.square() * 0.3 * (1.25 - 0.25 * StudyMotion.settle(t));
          g.setStroke(
              new BasicStroke(
                  (float) Math.max(2, grid.square() * 0.075),
                  BasicStroke.CAP_ROUND,
                  BasicStroke.JOIN_MITER));
          g.setColor(StudyUi.alpha(onBlack ? StudyUi.TEXT : new Color(0x1c, 0x1c, 0x1e), t));
          for (int point : all) {
            java.awt.geom.Path2D triangle = new java.awt.geom.Path2D.Double();
            double x = grid.x(point);
            double y = grid.y(point) + radius * 0.12;
            triangle.moveTo(x, y - radius);
            triangle.lineTo(x + radius * 0.87, y + radius * 0.5);
            triangle.lineTo(x - radius * 0.87, y + radius * 0.5);
            triangle.closePath();
            g.draw(triangle);
          }
        });
  }

  private static final double SEEN_THROUGH = 0.68;

  /** A ring around a point. */
  StudyBoard ring(int point, Color color, int at) {
    return add(
        at,
        220,
        (g, grid, t) -> {
          double square = grid.square();
          double radius = square * (0.5 + 0.35 * (1 - StudyMotion.settle(t)));
          g.setStroke(new BasicStroke((float) Math.max(2.4, square * 0.09)));
          g.setColor(StudyUi.alpha(color, t));
          g.draw(
              new Ellipse2D.Double(
                  grid.x(point) - radius, grid.y(point) - radius, 2 * radius, 2 * radius));
        });
  }

  /** A stone set down by hand: it comes from just above the point and lands. */
  StudyBoard stone(int point, boolean black, String number, int at) {
    return add(
        at,
        170,
        (g, grid, t) -> paintStone(g, grid, point, black, number, Math.min(1, t * 2.4), t));
  }

  /** A stone that is only thought of: it comes, stays for {@code hold} milliseconds and fades. */
  StudyBoard imagine(int point, boolean black, String number, int at, int hold) {
    int in = 150;
    int out = 320;
    int all = in + hold + out;
    return add(
        at,
        all,
        (g, grid, t) -> {
          double millis = t * all;
          double there = Math.min(1, millis / in) * Math.min(1, Math.max(0, (all - millis) / out));
          paintStone(g, grid, point, black, number, there * 0.94, Math.min(1, millis / in));
        });
  }

  /** A stone lifted off the board. */
  StudyBoard lift(int point, boolean black, int at) {
    return add(at, 320, (g, grid, t) -> paintStone(g, grid, point, black, "", 1 - t, 1 - t));
  }

  /** The moves of a line one after the other, numbered from {@code first}. */
  StudyBoard line(List<Integer> points, boolean blackFirst, int first, int at, int beat) {
    boolean black = blackFirst;
    int start = at;
    int number = first;
    for (int point : points) {
      if (point >= 0) stone(point, black, first > 0 ? String.valueOf(number) : "", start);
      black = !black;
      number++;
      start += beat;
    }
    return this;
  }

  /** A stone that is not on the board, seen through: what somebody would have played. */
  StudyBoard ghost(int point, boolean black, String number, int at) {
    return add(
        at,
        260,
        (g, grid, t) -> {
          paintStone(g, grid, point, black, "", t * SEEN_THROUGH, 1);
          if (number.isEmpty()) return;
          Graphics2D own = (Graphics2D) g.create();
          own.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (fade * t)));
          paintNumber(own, grid.square(), grid.x(point), grid.y(point), black, number);
          own.dispose();
        });
  }

  private void paintStone(
      Graphics2D g, Grid grid, int point, boolean black, String number, double alpha, double down) {
    if (alpha <= 0) return;
    double square = grid.square();
    double settled = StudyMotion.settle(Math.max(0, Math.min(1, down)));
    double size = square * (0.97 + 0.16 * (1 - settled));
    double x = grid.x(point);
    double y = grid.y(point) - square * 0.3 * (1 - settled);
    Graphics2D stoneGraphics = (Graphics2D) g.create();
    stoneGraphics.setComposite(
        AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (fade * Math.min(1, alpha))));
    stoneGraphics.setColor(new Color(0, 0, 0, 60));
    double shadow = square * (0.04 + 0.22 * (1 - settled));
    stoneGraphics.fill(
        new Ellipse2D.Double(
            grid.x(point) - size / 2 + shadow / 2, grid.y(point) - size / 2 + shadow, size, size));
    java.awt.geom.AffineTransform view = stoneGraphics.getTransform();
    double pixels = Math.max(1, view.getScaleX());
    BufferedImage picture = stones.stone(black, (int) Math.round(square * 0.97 * pixels));
    if (picture != null) {
      stoneGraphics.setRenderingHint(
          java.awt.RenderingHints.KEY_INTERPOLATION,
          java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      stoneGraphics.translate(x - size / 2, y - size / 2);
      stoneGraphics.scale(size / picture.getWidth(), size / picture.getHeight());
      stoneGraphics.drawImage(picture, 0, 0, null);
      stoneGraphics.setTransform(view);
    } else {
      Ellipse2D disc = new Ellipse2D.Double(x - size / 2, y - size / 2, size, size);
      stoneGraphics.setColor(black ? new Color(0x1c, 0x1c, 0x1e) : new Color(0xf4, 0xf2, 0xec));
      stoneGraphics.fill(disc);
      stoneGraphics.setColor(new Color(0, 0, 0, 90));
      stoneGraphics.setStroke(new BasicStroke(1f));
      stoneGraphics.draw(disc);
    }
    if (number != null && !number.isEmpty()) {
      paintNumber(stoneGraphics, square, x, y, black, number);
    }
    stoneGraphics.dispose();
  }

  private static void paintNumber(
      Graphics2D g, double square, double x, double y, boolean black, String number) {
    g.setFont(StudyUi.font(number, true, (int) Math.round(Math.max(11, square * 0.56))));
    FontMetrics metrics = g.getFontMetrics();
    g.setColor(black ? new Color(0xf4, 0xf2, 0xec) : new Color(0x1c, 0x1c, 0x1e));
    g.drawString(
        number,
        (float) (x - metrics.stringWidth(number) / 2.0),
        StudyUi.baseline(metrics, (float) y));
  }

  private StudyBoard add(int at, int millis, Painter painter) {
    return add(at, millis, false, painter);
  }

  private StudyBoard add(int at, int millis, boolean under, Painter painter) {
    pieces.add(new Piece(base + at, millis, under, painter));
    end = Math.max(end, base + at + millis);
    return this;
  }

  // Showing it

  /** Lays the drawing over {@code board}, in the parent's pixels, and lets its pieces come in. */
  void play(Rectangle board) {
    play(board, () -> {});
  }

  void play(Rectangle board, Runnable done) {
    if (board == null || pieces.isEmpty()) return;
    setBounds(board);
    setVisible(true);
    int from = base;
    int all = end - from;
    motion.play(
        all,
        t -> {
          now = from + t * all;
          repaint();
        },
        done);
  }

  /** Fades everything out, then clears the board. */
  void leave(int millis, Runnable done) {
    motion.play(
        millis,
        t -> {
          fade = 1 - t;
          repaint();
        },
        () -> {
          clear();
          done.run();
        });
  }

  /** Everything is in at once, for tests and pictures. */
  void settle() {
    motion.finish();
    now = end;
    repaint();
  }

  /** Follows the board to another place or size. */
  void follow(Rectangle board) {
    if (isVisible() && board != null && !board.equals(getBounds())) setBounds(board);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    // The board was painted just before this; in a window of another size it has moved by then.
    Rectangle below = board.get();
    if (below != null && !below.equals(getBounds())) {
      SwingUtilities.invokeLater(() -> follow(board.get()));
    }
    Grid lines = grid.get();
    if (lines == null || lines.square() < 4 || pieces.isEmpty() || fade <= 0) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      if (fade < 1) {
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) fade));
      }
      paint(g, lines, true);
      paint(g, lines, false);
    } finally {
      g.dispose();
    }
  }

  private void paint(Graphics2D g, Grid lines, boolean under) {
    for (Piece piece : pieces) {
      if (piece.under() != under) continue;
      double t = piece.millis() <= 0 ? 1 : (now - piece.at()) / piece.millis();
      if (t > 0) piece.painter().paint(g, lines, Math.min(1, t));
    }
  }
}
