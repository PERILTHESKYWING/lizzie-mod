package featurecat.lizzie.gui;

import featurecat.lizzie.gui.ClawdMotion.Act;
import featurecat.lizzie.gui.ClawdMotion.Mood;
import featurecat.lizzie.gui.ClawdSprite.Pose;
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
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * The pop-up Grill Me shows on the board after an answer: a white cloud with one of Clawd's lines,
 * the rating's icon, and Clawd riding it, acting out the result. It rises in, rests long enough to
 * read and fades out; it never takes a click, so the board under it keeps working. It sits on the
 * half of the board away from the marks, so it never hides the answer.
 */
final class GrillPopup extends JComponent {
  /** What the pop-up says and shows. */
  record Content(
      String line,
      GrillQuips.Tone tone,
      Color color,
      featurecat.lizzie.training.GrillVerdict verdict,
      boolean gameMove,
      Act act,
      Mood mood,
      boolean clawd) {}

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
  private final Timer timer;
  private Content content;
  private Card card;
  private long shownAt = -1;

  /**
   * @param boardArea the board's bounds in this component's parent, or null when unknown
   */
  GrillPopup(LongSupplier clock, Supplier<Rectangle> boardArea) {
    this.clock = clock;
    this.boardArea = boardArea;
    timer = new Timer(0, event -> tick());
    timer.setRepeats(false);
    setOpaque(false);
    setFocusable(false);
    setVisible(false);
  }

  /**
   * Shows {@code next}; {@code marks} are the board points the card must not hide. The component
   * takes only the card's bounds, so its frames repaint just that part of the window.
   */
  void show(Content next, List<int[]> marks, int rows) {
    Rectangle area = boardArea.get();
    if (next == null || area == null || area.width < 120 || area.height < 120) {
      dismiss();
      return;
    }
    content = next;
    Graphics2D scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
    try {
      GrillMeStyle.smooth(scratch);
      card = Card.of(scratch, next, area, placeOnTop(marks, rows));
    } finally {
      scratch.dispose();
    }
    shownAt = clock.getAsLong();
    setBounds(card.bounds());
    setVisible(true);
    repaint();
    schedule();
  }

  void dismiss() {
    timer.stop();
    content = null;
    card = null;
    shownAt = -1;
    if (isVisible()) {
      setVisible(false);
    }
  }

  boolean showing() {
    return content != null;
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
    if (elapsed >= Timeline.total(content.line())) {
      dismiss();
      return;
    }
    repaint();
    schedule();
  }

  private void schedule() {
    if (content == null) {
      timer.stop();
      return;
    }
    long elapsed = clock.getAsLong() - shownAt;
    long delay;
    if (Timeline.moving(content.line(), elapsed)) {
      delay = 16;
    } else {
      long outStart = Timeline.IN + Timeline.rest(content.line());
      delay = outStart - elapsed;
      if (content.clawd()) {
        delay = Math.min(delay, clawdNext(elapsed));
      }
    }
    timer.setInitialDelay((int) Math.max(1, Math.min(60_000, delay)));
    timer.restart();
  }

  private long clawdNext(long elapsed) {
    Act act = content.act();
    if (act != null && elapsed < ClawdMotion.duration(act)) {
      return Math.max(16, ClawdMotion.next(act, elapsed));
    }
    long since = act == null ? elapsed : elapsed - ClawdMotion.duration(act);
    return Math.max(16, ClawdMotion.next(content.mood(), since));
  }

  private Pose pose(long elapsed) {
    Act act = content.act();
    if (act != null && elapsed < ClawdMotion.duration(act)) {
      return ClawdMotion.pose(act, elapsed, content.color());
    }
    long since = act == null ? elapsed : elapsed - ClawdMotion.duration(act);
    return ClawdMotion.pose(content.mood(), since);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (content == null || card == null) {
      return;
    }
    long elapsed = clock.getAsLong() - shownAt;
    double alpha = Timeline.alpha(content.line(), elapsed);
    if (alpha <= 0) {
      return;
    }
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      GrillMeStyle.smooth(g);
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
      g.translate(-getX(), -getY());
      g.translate(0, Math.round(Timeline.drop(elapsed, card.drop())));
      paintCard(g, elapsed);
    } finally {
      g.dispose();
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
      int clawdScale,
      int drop,
      List<GrillMeStyle.Line> lines,
      boolean clawd) {

    static Card of(Graphics2D g, Content content, Rectangle board, boolean onTop) {
      double scale = Math.max(0.75, Math.min(1.5, Math.min(board.width, board.height) / 760.0));
      int textSize = (int) Math.round(24 * scale);
      int padding = (int) Math.round(18 * scale);
      int icon = (int) Math.round(19 * scale);
      int clawdScale = Math.max(2, (int) Math.round(2 * scale));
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
      int clawdHeight =
          content.clawd()
              ? (ClawdSprite.ROWS * ClawdSprite.UNIT + ClawdMotion.HEADROOM) * clawdScale
              : 0;
      int puff = (int) Math.round(height * 0.42);
      int x = board.x + (board.width - width) / 2;
      int y =
          onTop
              ? board.y + (int) (board.height * 0.1) + Math.max(clawdHeight, puff)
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
          clawdScale,
          (int) Math.round(14 * scale),
          lines,
          content.clawd());
    }

    /** Everything the card paints: puffs, Clawd above it, the band and shadow below. */
    Rectangle bounds() {
      int clawdHeight =
          clawd ? (ClawdSprite.ROWS * ClawdSprite.UNIT + ClawdMotion.HEADROOM) * clawdScale : 0;
      int above = Math.max(clawdHeight, puff) + 4;
      int below = edge + 3 + drop + 6;
      return new Rectangle(x - 6, y - above, width + 12, height + above + below);
    }
  }

  private void paintCard(Graphics2D g, long elapsed) {
    int x = card.x();
    int y = card.y();
    Shape cloud = cloud(x, y, card.width(), card.height(), card.puff(), card.clawd());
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
    if (card.clawd()) {
      Graphics2D clawd = (Graphics2D) g.create();
      try {
        int s = card.clawdScale();
        // Stand where the body's top is flat, past the rounded corner.
        clawd.translate(x + Math.max(card.padding(), card.height() * 0.3), y);
        clawd.scale(s, s);
        ClawdSprite.paint(clawd, 0, 0, ClawdSprite.UNIT, pose(elapsed));
      } finally {
        clawd.dispose();
      }
    }
  }

  /**
   * The card's outline: a rounded body with puffs of cloud along its top. With Clawd on board the
   * left of the top stays flat, so he stands level.
   */
  static Shape cloud(int x, int y, int width, int height, int puff, boolean flatLeft) {
    Area area =
        new Area(new RoundRectangle2D.Float(x, y, width, height, height * 0.8f, height * 0.8f));
    double[][] puffs =
        flatLeft
            ? new double[][] {{0.56, 0.78}, {0.74, 1.0}, {0.9, 0.7}}
            : new double[][] {{0.2, 0.72}, {0.42, 1.0}, {0.66, 0.84}, {0.86, 0.66}};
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
