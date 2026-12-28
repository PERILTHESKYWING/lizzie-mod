package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.StudyQuery;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import javax.swing.Timer;

/**
 * The board of the practice window, in the look of the main one. It shows a position, sets stones
 * down and lifts captured ones as they come, and has a {@link StudyBoard} over it for what the
 * drills draw.
 */
final class PracticeBoard extends StudyPart {
  private static final int LAND_MILLIS = 190;
  private static final int LIFT_MILLIS = 340;
  private static final Color PLAIN_WOOD = new Color(0xD9, 0xAE, 0x68);
  private static final Color INK = new Color(0x1E, 0x16, 0x0C);

  /** The room for the names of the lines, left of the board and under it, in squares. */
  private static final double NAMES = 0.7;

  /** The narrowest square whose name can still be read; smaller boards go without. */
  private static final double READABLE = 14;

  /** A captured stone on its way off the board. */
  private record Lifted(int point, boolean black) {}

  private final PracticeDesk desk;
  private final StudyBoard overlay;
  private final StudyMotion motion = new StudyMotion();
  private final Map<Integer, String> numbers = new HashMap<>();
  private final List<Lifted> lifted = new ArrayList<>();
  private GoPosition position = new GoPosition(19, 19);
  private Set<Integer> hidden = Set.of();
  private Set<Integer> ringed = Set.of();
  private Color ringColour = PLAIN_WOOD;
  private int landing = -1;
  private int last = -1;
  private double moved = 1;
  private IntConsumer clicked = point -> {};
  private IntConsumer landed = captured -> {};
  private Boolean ghost;
  private int hover = -1;
  private Timer player;
  private BufferedImage face;
  private Object faceOf;

  PracticeBoard(PracticeDesk desk) {
    this.desk = desk;
    this.overlay =
        new StudyBoard(this::grid, desk::stone)
            .over(point -> position.get(point) != GoPosition.EMPTY);
    setLayout(null);
    add(overlay);
    MouseAdapter mouse =
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            int point = pointAt(event.getPoint());
            if (event.getButton() == MouseEvent.BUTTON1 && point >= 0) clicked.accept(point);
          }

          @Override
          public void mouseMoved(MouseEvent event) {
            hover(pointAt(event.getPoint()));
          }

          @Override
          public void mouseExited(MouseEvent event) {
            hover(-1);
          }
        };
    addMouseListener(mouse);
    addMouseMotionListener(mouse);
  }

  /** What the drills draw over the stones. */
  StudyBoard overlay() {
    return overlay;
  }

  void onClick(IntConsumer clicked) {
    this.clicked = clicked;
  }

  /** Hears of every stone that is set down, with how many it takes. */
  void onStone(IntConsumer landed) {
    this.landed = landed;
  }

  GoPosition position() {
    return position;
  }

  /** Shows a position at once, without marks and numbers. */
  void show(GoPosition next) {
    stop();
    overlay.clear();
    position = next.copy();
    numbers.clear();
    hidden = Set.of();
    ringed = Set.of();
    last = -1;
    repaint();
  }

  /** Marks the stone that was played last; -1 for none. */
  void last(int point) {
    last = point;
    repaint();
  }

  /** The stone under the mouse shows as this colour where one can be played; null for none. */
  void ghost(Boolean black) {
    ghost = black;
    repaint();
  }

  /** Stones that are off the board for now, such as ones taken for dead. */
  void hide(Set<Integer> points) {
    hidden = Set.copyOf(points);
    repaint();
  }

  /** A thin ring stays on these stones, to say which group it is about. */
  void ring(Set<Integer> points, Color colour) {
    ringed = Set.copyOf(points);
    ringColour = colour;
    repaint();
  }

  /** The rings that are there take another colour. */
  void ring(Color colour) {
    ring(ringed, colour);
  }

  /** Sets a stone down, with {@code number} on it unless that is "", and lifts what it captures. */
  void play(int point, byte colour, String number) {
    motion.finish();
    byte[] before = position.copyCells();
    position.play(point, colour);
    lifted.clear();
    landing = -1;
    if (point >= 0) {
      landing = point;
      last = point;
      for (int p = 0; p < before.length; p++) {
        if (before[p] == GoPosition.EMPTY || position.get(p) != GoPosition.EMPTY) continue;
        lifted.add(new Lifted(p, before[p] == GoPosition.BLACK));
        numbers.remove(p);
      }
      numbers.remove(point);
      if (!number.isEmpty()) numbers.put(point, number);
      landed.accept(lifted.size());
    }
    motion.play(
        lifted.isEmpty() ? LAND_MILLIS : LIFT_MILLIS,
        t -> {
          moved = t;
          repaint();
        },
        () -> {
          landing = -1;
          lifted.clear();
        });
  }

  /**
   * Plays moves one after the other, numbered from 1.
   *
   * @param beat the milliseconds from one stone to the next
   */
  void playOut(List<Integer> points, List<Byte> colours, int beat, Runnable done) {
    stop();
    int[] at = {0};
    player = new Timer(beat, null);
    player.setInitialDelay(Math.min(beat, 200));
    Timer own = player;
    player.addActionListener(
        event -> {
          if (at[0] >= points.size()) {
            own.stop();
            done.run();
            return;
          }
          play(points.get(at[0]), colours.get(at[0]), String.valueOf(at[0] + 1));
          at[0]++;
        });
    player.start();
  }

  /** Plays a line on from {@code from}, at most {@code most} moves of it. */
  void playLine(GoPosition from, List<String> line, int most, int beat) {
    show(from);
    List<Integer> points = new ArrayList<>();
    List<Byte> colours = new ArrayList<>();
    boolean black = from.isBlackToMove();
    for (String move : line) {
      int point = StudyQuery.point(move, from.width(), from.height());
      if (point < 0 || points.size() >= most) break;
      points.add(point);
      colours.add(black ? GoPosition.BLACK : GoPosition.WHITE);
      black = !black;
    }
    if (!points.isEmpty()) playOut(points, colours, beat, () -> {});
  }

  boolean isPlaying() {
    return player != null && player.isRunning();
  }

  /** Stops what is being played out. */
  void stop() {
    if (player != null) player.stop();
    player = null;
    motion.finish();
    landing = -1;
    lifted.clear();
  }

  /** Lets what was added to the overlay come in. */
  void draw(Runnable done) {
    overlay.play(new java.awt.Rectangle(0, 0, getWidth(), getHeight()), done);
  }

  void draw() {
    draw(() -> {});
  }

  private void hover(int point) {
    if (hover == point) return;
    hover = point;
    if (ghost != null) repaint();
  }

  StudyBoard.Grid grid() {
    int columns = position.width();
    int rows = position.height();
    double names = isNamed() ? NAMES : 0;
    double square =
        Math.min(getWidth() / (columns + 0.4 + names), getHeight() / (rows + 0.4 + names));
    return new StudyBoard.Grid(
        (getWidth() - square * (columns - 1 - names)) / 2,
        (getHeight() - square * (rows - 1 + names)) / 2,
        square,
        square,
        columns);
  }

  /** Whether there is room for names of the lines that can be read. */
  private boolean isNamed() {
    double across = getWidth() / (position.width() + 0.4 + NAMES);
    double down = getHeight() / (position.height() + 0.4 + NAMES);
    return Math.min(across, down) >= READABLE;
  }

  int pointAt(Point at) {
    StudyBoard.Grid grid = grid();
    int x = (int) Math.round((at.x - grid.left()) / grid.across());
    int y = (int) Math.round((at.y - grid.top()) / grid.down());
    if (x < 0 || y < 0 || x >= position.width() || y >= position.height()) return -1;
    return y * position.width() + x;
  }

  @Override
  public void doLayout() {
    overlay.follow(new java.awt.Rectangle(0, 0, getWidth(), getHeight()));
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      StudyBoard.Grid grid = grid();
      if (grid.square() < 4) return;
      paintFace(g, grid);
      double square = grid.square();
      for (Lifted stone : lifted) {
        paintStone(g, grid, stone.point(), stone.black(), 1 - moved, 1 - moved);
      }
      for (int p = 0; p < position.width() * position.height(); p++) {
        byte stone = position.get(p);
        if (stone == GoPosition.EMPTY || hidden.contains(p)) continue;
        boolean black = stone == GoPosition.BLACK;
        double down = p == landing ? StudyMotion.part(moved, 0, landMillisShare()) : 1;
        paintStone(g, grid, p, black, Math.min(1, down * 2.4), down);
        if (ringed.contains(p) && down >= 1) paintRing(g, grid, p, ringColour, 1);
        String number = numbers.get(p);
        if (number != null) paintNumber(g, grid, p, black, number);
        else if (p == last && numbers.isEmpty()) paintLast(g, grid, p, black);
      }
      if (ghost != null && hover >= 0 && position.get(hover) == GoPosition.EMPTY) {
        paintStone(g, grid, hover, ghost, 0.5, 1);
      }
      if (square > 0) overlay.follow(new java.awt.Rectangle(0, 0, getWidth(), getHeight()));
    } finally {
      g.dispose();
    }
  }

  /** The ring that says which group it is about. */
  static void paintRing(Graphics2D g, StudyBoard.Grid grid, int point, Color colour, double alpha) {
    if (alpha <= 0) return;
    double square = grid.square();
    double wide = Math.max(1.6, square * 0.075);
    g.setColor(StudyUi.alpha(colour, alpha));
    g.setStroke(new BasicStroke((float) wide));
    g.draw(grid.circle(point, 0.97 - 1.4 * wide / square));
  }

  private double landMillisShare() {
    return lifted.isEmpty() ? 1 : LAND_MILLIS / (double) LIFT_MILLIS;
  }

  /** The wood and its lines, painted once per size and theme. */
  private void paintFace(Graphics2D g, StudyBoard.Grid grid) {
    AffineTransform view = g.getTransform();
    double scale = Math.max(1, view.getScaleX());
    int width = (int) Math.ceil(getWidth() * scale);
    int height = (int) Math.ceil(getHeight() * scale);
    BufferedImage wood = desk.wood();
    Object key =
        List.of(width, height, position.width(), position.height(), System.identityHashCode(wood));
    if (face == null || !key.equals(faceOf)) {
      face = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
      faceOf = key;
      Graphics2D f = face.createGraphics();
      StudyUi.smooth(f);
      f.scale(scale, scale);
      paintWood(f, wood, getWidth(), getHeight());
      paintLines(f, grid);
      if (isNamed()) paintNames(f, grid);
      f.dispose();
    }
    g.scale(1 / scale, 1 / scale);
    g.drawImage(face, 0, 0, null);
    g.setTransform(view);
  }

  static void paintWood(Graphics2D g, BufferedImage wood, int width, int height) {
    if (wood == null) {
      g.setColor(PLAIN_WOOD);
      g.fillRect(0, 0, width, height);
      return;
    }
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    double cover = Math.max(width / (double) wood.getWidth(), height / (double) wood.getHeight());
    double w = wood.getWidth() * cover;
    double h = wood.getHeight() * cover;
    g.drawImage(
        wood,
        (int) Math.floor((width - w) / 2),
        (int) Math.floor((height - h) / 2),
        (int) Math.ceil(w),
        (int) Math.ceil(h),
        null);
  }

  private void paintLines(Graphics2D g, StudyBoard.Grid grid) {
    int columns = position.width();
    int rows = position.height();
    double square = grid.square();
    double right = grid.left() + square * (columns - 1);
    double bottom = grid.top() + square * (rows - 1);
    g.setColor(INK);
    float thin = (float) Math.max(1, square / 34);
    for (int x = 0; x < columns; x++) {
      boolean edge = x == 0 || x == columns - 1;
      g.setStroke(new BasicStroke(edge ? thin * 1.8f : thin));
      double at = grid.left() + x * square;
      g.draw(new Line2D.Double(at, grid.top(), at, bottom));
    }
    for (int y = 0; y < rows; y++) {
      boolean edge = y == 0 || y == rows - 1;
      g.setStroke(new BasicStroke(edge ? thin * 1.8f : thin));
      double at = grid.top() + y * square;
      g.draw(new Line2D.Double(grid.left(), at, right, at));
    }
    double dot = Math.max(2.4, square * 0.095);
    for (int point : stars(columns, rows)) {
      g.fill(new Ellipse2D.Double(grid.x(point) - dot, grid.y(point) - dot, 2 * dot, 2 * dot));
    }
  }

  /** Letters under the board and numbers left of it, so that a move that is named can be found. */
  private void paintNames(Graphics2D g, StudyBoard.Grid grid) {
    int columns = position.width();
    int rows = position.height();
    double square = grid.square();
    double away = square * (0.5 + 0.2 + NAMES) / 1.5;
    g.setColor(INK);
    g.setFont(StudyUi.font("A1", true, (int) Math.round(Math.max(10, square * 0.42))));
    FontMetrics metrics = g.getFontMetrics();
    for (int x = 0; x < columns; x++) {
      String name = StudyQuery.name(x, columns, rows).replaceAll("[0-9]", "");
      double bottom = grid.top() + square * (rows - 1) + away;
      g.drawString(
          name,
          (float) (grid.x(x) - metrics.stringWidth(name) / 2.0),
          StudyUi.baseline(metrics, (float) bottom));
    }
    for (int y = 0; y < rows; y++) {
      String name = String.valueOf(rows - y);
      g.drawString(
          name,
          (float) (grid.left() - away - metrics.stringWidth(name) / 2.0),
          StudyUi.baseline(metrics, (float) (grid.top() + y * square)));
    }
  }

  private static List<Integer> stars(int columns, int rows) {
    List<Integer> stars = new ArrayList<>();
    if (columns != rows || columns < 9) return stars;
    int edge = columns >= 13 ? 3 : 2;
    int[] lines =
        columns >= 19
            ? new int[] {edge, columns / 2, columns - 1 - edge}
            : new int[] {edge, columns - 1 - edge};
    for (int y : lines) for (int x : lines) stars.add(y * columns + x);
    if (columns < 19 && columns % 2 == 1) stars.add(columns / 2 * columns + columns / 2);
    return stars;
  }

  private void paintStone(
      Graphics2D g, StudyBoard.Grid grid, int point, boolean black, double alpha, double down) {
    if (alpha <= 0) return;
    double square = grid.square();
    double settled = StudyMotion.settle(Math.max(0, Math.min(1, down)));
    double size = square * (0.97 + 0.16 * (1 - settled));
    double x = grid.x(point);
    double y = grid.y(point) - square * 0.3 * (1 - settled);
    Graphics2D s = (Graphics2D) g.create();
    s.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, alpha)));
    double shadow = square * (0.05 + 0.22 * (1 - settled));
    s.setColor(new Color(0, 0, 0, 58));
    s.fill(
        new Ellipse2D.Double(
            grid.x(point) - size / 2 + shadow / 2, grid.y(point) - size / 2 + shadow, size, size));
    paintDisc(s, black, x, y, size, square * 0.97);
    s.dispose();
  }

  /**
   * Draws the theme's stone with its middle at a point.
   *
   * @param asked the size to ask the theme for, so that a stone in motion is always the same
   *     picture
   */
  private void paintDisc(
      Graphics2D s, boolean black, double x, double y, double size, double asked) {
    double pixels = Math.max(1, s.getTransform().getScaleX());
    BufferedImage picture = desk.stone(black, (int) Math.round(asked * pixels));
    if (picture == null) {
      Ellipse2D disc = new Ellipse2D.Double(x - size / 2, y - size / 2, size, size);
      s.setColor(black ? new Color(0x1c, 0x1c, 0x1e) : new Color(0xf4, 0xf2, 0xec));
      s.fill(disc);
      s.setColor(new Color(0, 0, 0, 90));
      s.setStroke(new BasicStroke(1f));
      s.draw(disc);
    } else {
      s.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      s.translate(x - size / 2, y - size / 2);
      s.scale(size / picture.getWidth(), size / picture.getHeight());
      s.drawImage(picture, 0, 0, null);
    }
  }

  /** Draws a stone anywhere over the board, for a film. */
  void paintLoose(Graphics2D g, boolean black, double x, double y, double size, double alpha) {
    if (alpha <= 0) return;
    Graphics2D s = (Graphics2D) g.create();
    s.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, alpha)));
    paintDisc(s, black, x, y, size, size);
    s.dispose();
  }

  /**
   * Draws a stone on its point as the board itself does, for a film that sets it down.
   *
   * @param g where 0, 0 is the corner of what the board stands in
   * @param down from 0 in the air to 1 on the board
   */
  void paintSet(Graphics2D g, int point, boolean black, double alpha, double down) {
    Graphics2D s = (Graphics2D) g.create();
    s.translate(getX(), getY());
    StudyBoard.Grid grid = grid();
    paintStone(s, grid, point, black, alpha, down);
    if (ringed.contains(point)) paintRing(s, grid, point, ringColour, Math.max(0, 3 * down - 2));
    if (point == last && down >= 1) paintLast(s, grid, point, black);
    s.dispose();
  }

  private void paintNumber(
      Graphics2D g, StudyBoard.Grid grid, int point, boolean black, String number) {
    double square = grid.square();
    double size = Math.max(11, square * 0.56);
    g.setFont(StudyUi.font(number, true, (int) Math.round(size)));
    FontMetrics metrics = g.getFontMetrics();
    double wide = metrics.stringWidth(number) / (square * 0.76);
    if (wide > 1) {
      g.setFont(StudyUi.font(number, true, (int) Math.max(9, size / wide)));
      metrics = g.getFontMetrics();
    }
    g.setColor(black ? new Color(0xf4, 0xf2, 0xec) : new Color(0x1c, 0x1c, 0x1e));
    g.drawString(
        number,
        (float) (grid.x(point) - metrics.stringWidth(number) / 2.0),
        StudyUi.baseline(metrics, (float) grid.y(point)));
  }

  private void paintLast(Graphics2D g, StudyBoard.Grid grid, int point, boolean black) {
    double radius = grid.square() * 0.22;
    g.setColor(black ? new Color(0xf4, 0xf2, 0xec) : new Color(0x1c, 0x1c, 0x1e));
    g.setStroke(new BasicStroke((float) Math.max(1.6, grid.square() * 0.06)));
    g.draw(
        new Ellipse2D.Double(
            grid.x(point) - radius, grid.y(point) - radius, 2 * radius, 2 * radius));
  }
}
