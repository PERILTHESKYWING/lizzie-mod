package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Point;
import java.awt.Stroke;
import java.util.function.BooleanSupplier;
import javax.swing.Timer;

/**
 * Motion for the winrate graph. The current-move marker glides to a new move instead of jumping,
 * with a soft playhead line through it that fades as it arrives, and a newly loaded game draws its
 * curve in from left to right.
 *
 * <p>Only these frames redraw the graph pane (about a millisecond each); nothing runs while the
 * graph is still. A value that changes while the same move stays selected (analysis going on) is
 * shown at once, so the marker never lags behind the curve under it.
 */
final class WinrateGraphMotion {
  static final long GLIDE_NANOS = 190_000_000L;
  static final long REVEAL_NANOS = 650_000_000L;
  static final int FRAME_MS = 15;
  private static final Color PLAYHEAD = new Color(255, 255, 255);

  /** Opacity of the playhead at the start of a glide. */
  static final int PLAYHEAD_ALPHA = 56;

  private final Runnable frameRequest;
  private boolean enabled = true;
  private Timer frameTimer;

  private Object markerNode;
  private double fromX, fromY, toX, toY;
  private long glideStart = Long.MIN_VALUE;
  private boolean hasMarker;

  private Object game;
  private boolean revealPending;
  private long revealStart = Long.MIN_VALUE;

  WinrateGraphMotion(Runnable frameRequest) {
    this.frameRequest = frameRequest;
  }

  /** Turns the motion off (everything shows at its place at once) or on. */
  void setEnabled(boolean enabled) {
    this.enabled = enabled;
    if (!enabled) {
      glideStart = Long.MIN_VALUE;
      revealStart = Long.MIN_VALUE;
      revealPending = false;
    }
  }

  /** Ease-out cubic: quick at first, settling softly. */
  static double easeOut(double t) {
    double inverse = 1 - Math.max(0, Math.min(1, t));
    return 1 - inverse * inverse * inverse;
  }

  /** Ease-in-out cubic, for the draw-in sweep. */
  static double easeInOut(double t) {
    double c = Math.max(0, Math.min(1, t));
    return c < 0.5 ? 4 * c * c * c : 1 - Math.pow(-2 * c + 2, 3) / 2;
  }

  /**
   * Notes the game shown. A different game draws its curve in once it has one; {@code hasCurve}
   * says whether at least one segment of the curve is drawn (asked only while waiting for it).
   */
  void showGame(Object gameKey, BooleanSupplier hasCurve, long now) {
    if (gameKey != game) {
      game = gameKey;
      revealPending = enabled;
      revealStart = Long.MIN_VALUE;
    }
    if (revealPending && hasCurve.getAsBoolean()) {
      revealPending = false;
      revealStart = now;
    }
  }

  /** How much of the plot width is drawn, 0 to 1, while a new game draws in; 1 once it is done. */
  double revealFraction(long now) {
    if (!enabled || revealStart == Long.MIN_VALUE) return 1;
    double t = (now - revealStart) / (double) REVEAL_NANOS;
    if (t >= 1) {
      revealStart = Long.MIN_VALUE;
      return 1;
    }
    return easeInOut(t);
  }

  /**
   * Where to draw the current-move marker whose true place is ({@code x}, {@code y}). It glides
   * there when the selected move changed and stays exact while the same move is updated.
   */
  Point markerAt(Object node, int x, int y, long now) {
    if (!enabled || !hasMarker) {
      jumpTo(node, x, y);
      return new Point(x, y);
    }
    if (node != markerNode) {
      Point shown = current(now);
      fromX = shown.x;
      fromY = shown.y;
      glideStart = now;
      markerNode = node;
    } else if (glideStart == Long.MIN_VALUE) {
      jumpTo(node, x, y);
      return new Point(x, y);
    }
    toX = x;
    toY = y;
    return current(now);
  }

  private void jumpTo(Object node, int x, int y) {
    markerNode = node;
    fromX = toX = x;
    fromY = toY = y;
    glideStart = Long.MIN_VALUE;
    hasMarker = true;
  }

  private Point current(long now) {
    if (glideStart == Long.MIN_VALUE) {
      return new Point((int) Math.round(toX), (int) Math.round(toY));
    }
    double t = (now - glideStart) / (double) GLIDE_NANOS;
    if (t >= 1) {
      glideStart = Long.MIN_VALUE;
      return new Point((int) Math.round(toX), (int) Math.round(toY));
    }
    double e = easeOut(t);
    return new Point(
        (int) Math.round(fromX + (toX - fromX) * e), (int) Math.round(fromY + (toY - fromY) * e));
  }

  /**
   * Places the current-move markers ({@code movePoint} and {@code scorePoint}, either may be null)
   * for this frame and, while they glide, draws the playhead through them (a still graph keeps no
   * guide line at the current move). Returns both points moved by the same glide, so the two
   * markers travel together.
   */
  int[][] glide(
      Object node, int[] movePoint, int[] scorePoint, int[] plot, long now, Graphics2D g) {
    int[] anchor = movePoint != null ? movePoint : scorePoint;
    if (anchor == null) {
      forgetMarker();
      return new int[][] {null, null};
    }
    Point shown = markerAt(node, anchor[0], anchor[1], now);
    int dx = shown.x - anchor[0];
    int dy = shown.y - anchor[1];
    double left = glideLeft(now);
    if (plot[3] > 0 && left > 0) paintPlayhead(g, shown.x, plot[1], plot[1] + plot[3], left);
    return new int[][] {shifted(movePoint, dx, dy), shifted(scorePoint, dx, dy)};
  }

  /** How much of the current glide is still ahead, 1 at its start and 0 once it has arrived. */
  double glideLeft(long now) {
    if (glideStart == Long.MIN_VALUE) return 0;
    return 1 - easeOut((now - glideStart) / (double) GLIDE_NANOS);
  }

  private static int[] shifted(int[] point, int dx, int dy) {
    return point == null ? null : new int[] {point[0] + dx, point[1] + dy};
  }

  /**
   * Whether the game has a curve to draw in yet: two analysed positions on the main line, counted
   * from the root, so a game being analysed live draws in as soon as its first segment exists.
   */
  static boolean hasCurve(BoardHistoryNode anyNode) {
    if (anyNode == null) return false;
    BoardHistoryNode node = anyNode;
    while (node.previous().isPresent()) node = node.previous().get();
    int analysed = 0;
    while (node != null) {
      BoardData data = node.getData();
      if (data != null && data.hasPrimaryAnalysisPayload() && ++analysed >= 2) return true;
      node = node.next().orElse(null);
    }
    return false;
  }

  /**
   * While a game draws in, limits what is drawn after this call (curves, fill, labels, axis
   * numbers) to the part of the plot already swept; the background and grid are drawn before.
   */
  static void clipToReveal(
      double fraction, int plotX, int plotWidth, int[] pane, Graphics2D... layers) {
    if (fraction >= 1) return;
    int right = plotX + (int) Math.round(Math.max(0, fraction) * plotWidth);
    for (Graphics2D layer : layers) {
      if (layer != null) layer.clipRect(pane[0], pane[1], right - pane[0], pane[3]);
    }
  }

  /** Forgets the marker, e.g. when the graph is hidden or resized, so it next appears in place. */
  void forgetMarker() {
    hasMarker = false;
    glideStart = Long.MIN_VALUE;
  }

  /** Whether the last frame was mid-animation, so another one is due. */
  boolean isAnimating() {
    return glideStart != Long.MIN_VALUE || revealStart != Long.MIN_VALUE;
  }

  /** Asks for the next frame while something moves; frames stop by themselves after. */
  void requestFrameIfAnimating() {
    if (!isAnimating() || frameRequest == null) return;
    if (frameTimer == null) {
      frameTimer = new Timer(FRAME_MS, event -> frameRequest.run());
      frameTimer.setRepeats(false);
    }
    if (!frameTimer.isRunning()) frameTimer.start();
  }

  /**
   * A thin vertical line through the current move, fading out towards the top and bottom of the
   * plot so it marks the column without competing with the curve.
   */
  static void paintPlayhead(Graphics2D g, int x, int top, int bottom, double strength) {
    if (bottom - top < 8) return;
    Paint previousPaint = g.getPaint();
    Stroke previousStroke = g.getStroke();
    int middle = (top + bottom) / 2;
    Color clear = new Color(PLAYHEAD.getRed(), PLAYHEAD.getGreen(), PLAYHEAD.getBlue(), 0);
    int alpha = (int) Math.round(PLAYHEAD_ALPHA * Math.max(0, Math.min(1, strength)));
    Color soft = new Color(PLAYHEAD.getRed(), PLAYHEAD.getGreen(), PLAYHEAD.getBlue(), alpha);
    g.setStroke(new BasicStroke(1f));
    g.setPaint(new GradientPaint(x, top, clear, x, middle, soft));
    g.drawLine(x, top, x, middle);
    g.setPaint(new GradientPaint(x, middle, soft, x, bottom, clear));
    g.drawLine(x, middle, x, bottom);
    g.setPaint(previousPaint);
    g.setStroke(previousStroke);
  }
}
