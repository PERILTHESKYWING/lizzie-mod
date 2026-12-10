package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Random;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * The pop-up Grill Me shows on the board after an answer: a white cloud with one of Clawd's lines
 * and the rating's icon. With Clawd on, he steps out of the panel into the board and acts the
 * result out in a short scene ({@link ClawdScene}): a sword slash, a stone of his own, a knock on
 * the screen or a peek in from the edge. It rises in, rests long enough to read and fades out; it
 * never takes a click, so the board under it keeps working. The card sits on the half of the board
 * away from the marks, so it never hides the answer.
 */
final class GrillPopup extends JComponent {
  /**
   * What the pop-up says and shows.
   *
   * @param scene Clawd's scene, or null for the card alone
   * @param target the board point a stone goes to in {@link ClawdScene.Kind#PLAY_STONE}, which
   *     plays as one of the ways Clawd places a stone that fits the point
   * @param blackStone the colour of that stone
   */
  record Content(
      String line,
      GrillQuips.Tone tone,
      Color color,
      featurecat.lizzie.training.GrillVerdict verdict,
      boolean gameMove,
      ClawdScene.Kind scene,
      int[] target,
      boolean blackStone) {

    /** Whether Clawd acts on the board. */
    boolean clawd() {
      return scene != null;
    }
  }

  /**
   * The board's grid in the pop-up's parent: where its first lines cross and how far apart they
   * are.
   */
  record Grid(double left, double top, double square) {}

  /** When the pop-up moves: in, rest and out, in milliseconds from its start. */
  static final class Timeline {
    static final long IN = 220;
    static final long OUT = 280;
    static final long MIN_REST = 1700;
    static final long MAX_REST = 2900;
    static final long PER_CHARACTER = 45;
    static final int FREE_CHARACTERS = 18;

    private Timeline() {}

    /** How long the pop-up rests for a line: longer lines get time to be read. */
    static long rest(String line) {
      int length = line == null ? 0 : line.codePointCount(0, line.length());
      long extra = Math.max(0, length - FREE_CHARACTERS) * PER_CHARACTER;
      return Math.min(MAX_REST, MIN_REST + extra);
    }

    static long total(String line) {
      return IN + rest(line) + OUT;
    }

    /** Opacity at {@code elapsed}. */
    static double alpha(String line, long elapsed) {
      if (elapsed < 0 || elapsed >= total(line)) {
        return 0;
      }
      if (elapsed < IN) {
        return GrillMeStyle.easeOut(elapsed / (double) IN);
      }
      long outStart = IN + rest(line);
      if (elapsed >= outStart) {
        return 1 - (elapsed - outStart) / (double) OUT;
      }
      return 1;
    }

    /** How far below its resting place the card is, in pixels, while it rises in. */
    static double drop(long elapsed, double distance) {
      if (elapsed >= IN) {
        return 0;
      }
      return (1 - GrillMeStyle.easeOut(Math.max(0, elapsed) / (double) IN)) * distance;
    }

    /** Whether the card is moving (rising in or fading out), so frames are needed. */
    static boolean moving(String line, long elapsed) {
      return elapsed < IN || (elapsed >= IN + rest(line) && elapsed < total(line));
    }
  }

  /** The part of the board the card sits over: true for the top half. */
  static boolean placeOnTop(List<int[]> marks, int rows) {
    int top = 0;
    int bottom = 0;
    for (int[] point : marks) {
      if (point == null || point.length < 2) {
        continue;
      }
      double at = (point[1] + 0.5) / Math.max(1, rows);
      if (at >= 0.55) {
        bottom++;
      } else if (at <= 0.45) {
        top++;
      } else {
        top++;
        bottom++;
      }
    }
    return bottom > top;
  }

  private final LongSupplier clock;
  private final Supplier<Rectangle> boardArea;
  private final Supplier<Grid> grid;
  private final Timer timer;
  private Random random;
  private Content content;

  /** The scene that plays: for a stone, one of the ways Clawd plays it. */
  private ClawdScene.Kind playing;

  /** The way Clawd played the last stone, so the next one is played another way. */
  private ClawdScene.Kind lastStone;

  private Card card;
  private ClawdScene.Stage stage;
  private long hold;
  private long shownAt = -1;
  private ClawdScene.Frame painted;
  private Rectangle dirty;

  GrillPopup(LongSupplier clock, Supplier<Rectangle> boardArea) {
    this(clock, boardArea, () -> null);
  }

  /**
   * @param boardArea the board's bounds in this component's parent, or null when unknown
   * @param grid the board's grid in the same coordinates, or null when unknown
   */
  GrillPopup(LongSupplier clock, Supplier<Rectangle> boardArea, Supplier<Grid> grid) {
    this.clock = clock;
    this.boardArea = boardArea;
    this.grid = grid;
    this.random = new Random();
    timer = new Timer(0, event -> tick());
    timer.setRepeats(false);
    setOpaque(false);
    setFocusable(false);
    setVisible(false);
  }

  /**
   * Shows {@code next}; {@code marks} are the board points the card must not hide. The card alone
   * takes only its own bounds; a scene takes the board, and its frames repaint only the parts of it
   * that change.
   */
  void show(Content next, List<int[]> marks, int rows) {
    Rectangle area = boardArea.get();
    if (next == null || area == null || area.width < 120 || area.height < 120) {
      dismiss();
      return;
    }
    if (next.scene() == ClawdScene.Kind.PLAY_STONE && !onGrid(next.target(), rows)) {
      // Clawd only ever plays a stone on a real point: without one he waves instead.
      next =
          new Content(
              next.line(),
              next.tone(),
              next.color(),
              next.verdict(),
              next.gameMove(),
              ClawdScene.Kind.PEEK_UP,
              null,
              next.blackStone());
    }
    content = next;
    boolean onTop = next.scene() == ClawdScene.Kind.KNOCK || placeOnTop(marks, rows);
    hold = Timeline.rest(next.line()) - Timeline.MIN_REST;
    Graphics2D scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
    try {
      GrillMeStyle.smooth(scratch);
      card = Card.of(scratch, next, area, onTop);
    } finally {
      scratch.dispose();
    }
    stage = null;
    painted = null;
    dirty = null;
    playing = next.scene();
    if (next.clawd()) {
      stage = stage(next, area, grid.get(), rows, onTop);
      if (playing == ClawdScene.Kind.PLAY_STONE) {
        playing = ClawdStoneScenes.pick(stage, random, lastStone);
        lastStone = playing;
      }
      ClawdScene.Frame resting = ClawdScene.resting(playing, stage, hold);
      Rectangle2D body = ClawdScene.body(resting);
      Rectangle2D rig = ClawdStoneScenes.rigBounds(resting);
      if (rig != null) {
        body = body.createUnion(rig);
      }
      card =
          card.avoiding(
              new Rectangle2D.Double(
                  area.x + body.getX(), area.y + body.getY(), body.getWidth(), body.getHeight()),
              area);
      setBounds(area);
    } else {
      setBounds(card.bounds());
    }
    shownAt = clock.getAsLong();
    setVisible(true);
    repaint();
    schedule();
  }

  private static boolean onGrid(int[] point, int rows) {
    return point != null
        && point.length >= 2
        && point[0] >= 0
        && point[1] >= 0
        && point[0] < Math.max(rows, 1)
        && point[1] < Math.max(rows, 1);
  }

  /** Where a scene plays: the board, and the point a stone goes to in board pixels. */
  static ClawdScene.Stage stage(
      Content content, Rectangle area, Grid grid, int rows, boolean onTop) {
    Grid lines = grid;
    if (lines == null || lines.square() <= 0) {
      double square = Math.min(area.width, area.height) / (double) (Math.max(2, rows) + 1);
      lines =
          new Grid(
              area.x + (area.width - square * (rows - 1)) / 2.0,
              area.y + (area.height - square * (rows - 1)) / 2.0,
              square);
    }
    int[] target = content.target();
    double targetX = area.width / 2.0;
    double targetY = area.height / 2.0;
    if (target != null && target.length >= 2) {
      targetX = lines.left() + target[0] * lines.square() - area.x;
      targetY = lines.top() + target[1] * lines.square() - area.y;
    }
    return new ClawdScene.Stage(
        area.width, area.height, targetX, targetY, lines.square(), onTop, content.blackStone());
  }

  /** The random source that picks how Clawd plays a stone; tests pass a seeded one. */
  void random(Random value) {
    random = value;
  }

  /** The scene that plays now, or null: for a stone, the way Clawd plays it. */
  ClawdScene.Kind playing() {
    return content == null ? null : playing;
  }

  void dismiss() {
    timer.stop();
    content = null;
    playing = null;
    card = null;
    stage = null;
    painted = null;
    dirty = null;
    shownAt = -1;
    if (isVisible()) {
      setVisible(false);
    }
  }

  boolean showing() {
    return content != null;
  }

  /** Whether Clawd is out on the board in a scene, so he is not in the panel at the same time. */
  boolean clawdOnBoard() {
    return content != null && content.clawd();
  }

  /** The scene's frame now, or null without a scene. */
  ClawdScene.Frame frame() {
    if (content == null || stage == null) {
      return null;
    }
    return ClawdScene.frame(playing, stage, clock.getAsLong() - shownAt, hold);
  }

  ClawdScene.Stage stage() {
    return stage;
  }

  private long total() {
    return content.clawd() ? ClawdScene.duration(playing, hold) : Timeline.total(content.line());
  }

  Content content() {
    return content;
  }

  /** Never takes the mouse: clicks and hovers reach the board below. */
  @Override
  public boolean contains(int x, int y) {
    return false;
  }

  void tick() {
    if (content == null) {
      return;
    }
    long elapsed = clock.getAsLong() - shownAt;
    if (elapsed >= total()) {
      dismiss();
      return;
    }
    if (content.clawd()) {
      ClawdScene.Frame frame = frame();
      if (!frame.equals(painted)) {
        Rectangle next = dirty(frame);
        Rectangle union = dirty == null ? next : next.union(dirty);
        dirty = next;
        repaint(union);
      }
    } else {
      repaint();
    }
    schedule();
  }

  /** What a scene's frame paints, in this component's coordinates. */
  private Rectangle dirty(ClawdScene.Frame f) {
    Rectangle2D area = ClawdScene.reach(f);
    Rectangle2D rig = ClawdStoneScenes.rigBounds(f);
    if (rig != null) {
      area = area.createUnion(rig);
    }
    double c = f.cell();
    if (f.slash() >= 0) {
      area = area.createUnion(new Rectangle2D.Double(0, 0, stage.width(), stage.height()));
    }
    if (f.stoneAlpha() > 0 || f.ripple() >= 0) {
      double r = Math.max(f.stoneRadius(), stage.square()) * 3;
      area = area.createUnion(new Rectangle2D.Double(f.stoneX() - r, f.stoneY() - r, 2 * r, 2 * r));
    }
    if (f.knock() >= 0) {
      double r = c * 6;
      area = area.createUnion(new Rectangle2D.Double(f.knockX() - r, f.knockY() - r, 2 * r, 2 * r));
    }
    if (f.card() > 0 && card != null) {
      Rectangle bounds = card.bounds();
      area =
          area.createUnion(
              new Rectangle2D.Double(
                  bounds.x - getX(), bounds.y - getY(), bounds.width, bounds.height));
    }
    Rectangle out = area.getBounds();
    out.grow(2, 2);
    return out;
  }

  private void schedule() {
    if (content == null) {
      timer.stop();
      return;
    }
    long elapsed = clock.getAsLong() - shownAt;
    long delay;
    if (content.clawd() || Timeline.moving(content.line(), elapsed)) {
      delay = 16;
    } else {
      delay = Timeline.IN + Timeline.rest(content.line()) - elapsed;
    }
    timer.setInitialDelay((int) Math.max(1, Math.min(60_000, delay)));
    timer.restart();
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (content == null || card == null) {
      return;
    }
    long elapsed = clock.getAsLong() - shownAt;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      GrillMeStyle.smooth(g);
      if (content.clawd()) {
        ClawdScene.Frame frame = frame();
        painted = frame;
        if (dirty == null) {
          dirty = dirty(frame);
        }
        paintScene(g, frame);
        double alpha = frame.card();
        if (alpha > 0) {
          long since = elapsed - ClawdScene.cardAt(playing);
          g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
          g.translate(-getX(), -getY() + Math.round(Timeline.drop(since, card.drop())));
          paintCard(g);
        }
        return;
      }
      double alpha = Timeline.alpha(content.line(), elapsed);
      if (alpha <= 0) {
        return;
      }
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
      g.translate(-getX(), -getY());
      g.translate(0, Math.round(Timeline.drop(elapsed, card.drop())));
      paintCard(g);
    } finally {
      g.dispose();
    }
  }

  /**
   * One frame of Clawd's scene, in board pixels: effects behind him, Clawd, then what he throws.
   */
  private void paintScene(Graphics2D g, ClawdScene.Frame f) {
    if (f.slash() >= 0) {
      paintSlash(g, f.slash(), f.slash() < 1 ? 1 : f.afterglow());
    }
    if (f.ripple() >= 0) {
      paintRings(g, f.stoneX(), f.stoneY(), f.stoneRadius(), f.ripple(), 2.6);
    }
    ClawdRigs.paintBehind(g, f);
    if (f.clawd()) {
      Graphics2D clawd = (Graphics2D) g.create();
      try {
        clawd.translate(f.x(), f.floor());
        double scale = f.cell() / ClawdSprite.UNIT;
        clawd.scale(scale, scale);
        ClawdSprite.paint(clawd, 0, 0, ClawdSprite.UNIT, f.pose());
        ClawdProps.paint(clawd, 0, 0, ClawdSprite.UNIT, f.pose(), f.prop());
      } finally {
        clawd.dispose();
      }
    }
    ClawdRigs.paintFront(g, f);
    // The loose stone flies in front of him.
    if (f.stoneAlpha() > 0) {
      Graphics2D stone = (Graphics2D) g.create();
      try {
        stone.setComposite(
            AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) f.stoneAlpha()));
        GrillMeStyle.paintStone(
            stone,
            (int) Math.round(f.stoneX()),
            (int) Math.round(f.stoneY()),
            (int) Math.round(f.stoneRadius()),
            stage.blackStone());
      } finally {
        stone.dispose();
      }
    }
    if (f.knock() >= 0) {
      paintKnock(g, f.knockX(), f.knockY(), f.cell(), f.knock());
    }
  }

  /**
   * The sword's cut: a white crescent across the board with a thin blue edge, drawn as far as
   * {@code progress} and faded by {@code alpha}.
   */
  private void paintSlash(Graphics2D g, double progress, double alpha) {
    if (alpha <= 0 || progress <= 0) {
      return;
    }
    int steps = 40;
    int shown = Math.max(2, (int) Math.ceil(steps * Math.min(1, progress)));
    Point2D[] outer = new Point2D[shown + 1];
    Point2D[] inner = new Point2D[shown + 1];
    for (int i = 0; i <= shown; i++) {
      double u = Math.min(progress, i / (double) steps);
      Point2D p = ClawdScene.slashPoint(stage, u);
      Point2D q = ClawdScene.slashPoint(stage, Math.min(1, u + 0.01));
      Point2D r = ClawdScene.slashPoint(stage, Math.max(0, u - 0.01));
      double dx = q.getX() - r.getX();
      double dy = q.getY() - r.getY();
      double length = Math.max(1e-6, Math.hypot(dx, dy));
      // The normal on the outside of the sweep, away from its centre.
      double nx = dy / length;
      double ny = -dx / length;
      Point2D centre = ClawdScene.slashCentre(stage);
      if (nx * (p.getX() - centre.getX()) + ny * (p.getY() - centre.getY()) < 0) {
        nx = -nx;
        ny = -ny;
      }
      double thick = ClawdScene.slashThickness(stage, u);
      outer[i] = new Point2D.Double(p.getX() + nx * thick, p.getY() + ny * thick);
      inner[i] = new Point2D.Double(p.getX() - nx * thick * 0.15, p.getY() - ny * thick * 0.15);
    }
    Path2D crescent = new Path2D.Double();
    crescent.moveTo(outer[0].getX(), outer[0].getY());
    for (int i = 1; i <= shown; i++) {
      crescent.lineTo(outer[i].getX(), outer[i].getY());
    }
    for (int i = shown; i >= 0; i--) {
      crescent.lineTo(inner[i].getX(), inner[i].getY());
    }
    crescent.closePath();
    Path2D edge = new Path2D.Double();
    edge.moveTo(outer[0].getX(), outer[0].getY());
    for (int i = 1; i <= shown; i++) {
      edge.lineTo(outer[i].getX(), outer[i].getY());
    }
    Graphics2D s = (Graphics2D) g.create();
    try {
      s.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
      s.setColor(new Color(255, 255, 255, 240));
      s.fill(crescent);
      s.setColor(SLASH_EDGE);
      s.setStroke(
          new BasicStroke(
              (float) Math.max(2, stage.width() / 260.0),
              BasicStroke.CAP_ROUND,
              BasicStroke.JOIN_ROUND));
      s.draw(edge);
    } finally {
      s.dispose();
    }
  }

  private static final Color SLASH_EDGE = new Color(0x7f, 0xb8, 0xf0);

  /** Rings spreading out from a point: {@code spread} from 0 to 1, out to {@code reach} radii. */
  private static void paintRings(
      Graphics2D g, double cx, double cy, double radius, double spread, double reach) {
    Graphics2D r = (Graphics2D) g.create();
    try {
      for (int ring = 0; ring < 2; ring++) {
        double u = spread - ring * 0.25;
        if (u <= 0 || u >= 1) {
          continue;
        }
        double size = radius * (1.05 + (reach - 1.05) * GrillMeStyle.easeOut(u));
        float width = (float) Math.max(1.5, radius * 0.22 * (1 - u));
        r.setColor(new Color(255, 255, 255, (int) Math.round(230 * (1 - u))));
        r.setStroke(new BasicStroke(width));
        r.draw(new Ellipse2D.Double(cx - size, cy - size, size * 2, size * 2));
      }
    } finally {
      r.dispose();
    }
  }

  /** A knock on the screen: rings where the claw hits and short lines bursting out of it. */
  private static void paintKnock(Graphics2D g, double cx, double cy, double cell, double spread) {
    paintRings(g, cx, cy, cell * 1.4, spread, 3.6);
    if (spread >= 0.5) {
      return;
    }
    Graphics2D lines = (Graphics2D) g.create();
    try {
      double u = spread / 0.5;
      lines.setColor(new Color(255, 255, 255, (int) Math.round(240 * (1 - u))));
      lines.setStroke(
          new BasicStroke(
              (float) Math.max(2, cell * 0.4), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      for (double angle : new double[] {-150, -110, -70, -30, 10}) {
        double a = Math.toRadians(angle);
        double from = cell * (2.2 + 1.6 * u);
        double to = from + cell * 1.6;
        lines.draw(
            new java.awt.geom.Line2D.Double(
                cx + Math.cos(a) * from,
                cy + Math.sin(a) * from,
                cx + Math.cos(a) * to,
                cy + Math.sin(a) * to));
      }
    } finally {
      lines.dispose();
    }
  }

  Card card() {
    return card;
  }

  /**
   * Where the card goes and what it holds, in the parent's coordinates, worked out once when it is
   * shown: it scales with the board and sits on the half of it away from the marks.
   */
  record Card(
      int x,
      int y,
      int width,
      int height,
      int puff,
      int edge,
      int textSize,
      int padding,
      int icon,
      int lineHeight,
      int drop,
      List<GrillMeStyle.Line> lines) {

    static Card of(Graphics2D g, Content content, Rectangle board, boolean onTop) {
      double scale = Math.max(0.75, Math.min(1.5, Math.min(board.width, board.height) / 760.0));
      int textSize = (int) Math.round(24 * scale);
      int padding = (int) Math.round(18 * scale);
      int icon = (int) Math.round(19 * scale);
      int textRoom = (int) (board.width * 0.78) - padding * 3 - icon * 2;
      List<GrillMeStyle.Line> lines =
          GrillMeStyle.wrap(
              g,
              List.of(new GrillMeStyle.Run(content.line(), GrillMeStyle.TEXT, true)),
              textSize,
              textRoom);
      if (lines.size() > 2) {
        lines = lines.subList(0, 2);
      }
      int textWidth = 0;
      for (GrillMeStyle.Line row : lines) {
        textWidth = Math.max(textWidth, row.width());
      }
      int lineHeight = (int) Math.round(textSize * 1.32);
      int width = padding * 3 + icon * 2 + textWidth;
      int height = Math.max(icon * 2 + padding * 2, lines.size() * lineHeight + 30);
      int puff = (int) Math.round(height * 0.42);
      int x = board.x + (board.width - width) / 2;
      int y =
          onTop
              ? board.y + (int) (board.height * 0.1) + puff
              : board.y + (int) (board.height * 0.9) - height;
      int edge = Math.max(3, (int) Math.round(4 * scale));
      return new Card(
          x,
          y,
          width,
          height,
          puff,
          edge,
          textSize,
          padding,
          icon,
          lineHeight,
          (int) Math.round(14 * scale),
          lines);
    }

    /** Everything the card paints: puffs above it, the band and shadow below. */
    Rectangle bounds() {
      int above = puff + 4;
      int below = edge + 3 + drop + 6;
      return new Rectangle(x - 6, y - above, width + 12, height + above + below);
    }

    /**
     * The card moved off {@code clawd}: sideways to whichever side has room on the board, else up
     * above him; where there is no room at all, it stays.
     */
    Card avoiding(Rectangle2D clawd, Rectangle board) {
      Rectangle bounds = bounds();
      if (clawd == null || !clawd.intersects(bounds)) {
        return this;
      }
      int gap = 8;
      int left = (int) Math.floor(clawd.getMinX()) - gap - bounds.width;
      int right = (int) Math.ceil(clawd.getMaxX()) + gap;
      int up = (int) Math.floor(clawd.getMinY()) - gap - bounds.height;
      int shiftX = 0;
      int shiftY = 0;
      if (left >= board.x) {
        shiftX = left - bounds.x;
      } else if (right + bounds.width <= board.x + board.width) {
        shiftX = right - bounds.x;
      } else if (up >= board.y) {
        shiftY = up - bounds.y;
      } else {
        return this;
      }
      return new Card(
          x + shiftX,
          y + shiftY,
          width,
          height,
          puff,
          edge,
          textSize,
          padding,
          icon,
          lineHeight,
          drop,
          lines);
    }
  }

  private void paintCard(Graphics2D g) {
    int x = card.x();
    int y = card.y();
    Shape cloud = cloud(x, y, card.width(), card.height(), card.puff());
    // A white cloud resting on a band of the rating's colour, with a soft shadow on the board.
    g.setColor(new Color(16, 44, 86, 54));
    g.fill(AffineTransform.getTranslateInstance(0, card.edge() + 3).createTransformedShape(cloud));
    g.setColor(content.color());
    g.fill(AffineTransform.getTranslateInstance(0, card.edge()).createTransformedShape(cloud));
    g.setColor(GrillMeStyle.CARD);
    g.fill(cloud);
    int iconX = x + card.padding() + card.icon();
    int iconY = y + card.height() / 2;
    paintIcon(g, iconX, iconY, card.icon());
    int textX = iconX + card.icon() + card.padding();
    int textTop = y + (card.height() - card.lines().size() * card.lineHeight()) / 2;
    GrillMeStyle.paintLines(
        g,
        card.lines(),
        card.textSize(),
        textX,
        textTop + (int) Math.round(card.lineHeight() * 0.76),
        card.lineHeight());
  }

  /** The card's outline: a rounded body with puffs of cloud along its top. */
  static Shape cloud(int x, int y, int width, int height, int puff) {
    Area area =
        new Area(new RoundRectangle2D.Float(x, y, width, height, height * 0.8f, height * 0.8f));
    double[][] puffs = {{0.2, 0.72}, {0.42, 1.0}, {0.66, 0.84}, {0.86, 0.66}};
    for (double[] p : puffs) {
      double r = puff * p[1];
      double cx = x + width * p[0];
      double cy = y + r * 0.35;
      area.add(new Area(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2)));
    }
    return area;
  }

  private void paintIcon(Graphics2D g, int cx, int cy, int radius) {
    if (content.verdict() != null) {
      GrillMeStyle.paintVerdictIcon(g, content.verdict(), content.gameMove(), cx, cy, radius);
      return;
    }
    // Shown before any try: the engine's move, an "AI" disc.
    g.setColor(content.color());
    g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
    g.setColor(Color.WHITE);
    g.setStroke(new BasicStroke(Math.max(1.5f, radius / 8f)));
    String text = "AI";
    g.setFont(GrillMeStyle.font(text, Font.BOLD, Math.max(10, radius)));
    java.awt.FontMetrics metrics = g.getFontMetrics();
    g.drawString(
        text,
        cx - metrics.stringWidth(text) / 2,
        cy + (metrics.getAscent() - metrics.getDescent()) / 2);
  }
}
