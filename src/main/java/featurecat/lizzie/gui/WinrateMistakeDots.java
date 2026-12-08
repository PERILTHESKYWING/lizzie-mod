package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.analysis.MoveRankDefinition;
import featurecat.lizzie.analysis.MoveRankDefinition.Rank;
import featurecat.lizzie.rules.BoardData;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Coloured dots on the winrate curve at the moves that lost the most, in the same colours the board
 * uses for its move marks: inaccuracies small, mistakes larger, blunders largest. A game's turning
 * points can be found at a glance and clicked like any other point of the graph.
 */
final class WinrateMistakeDots {
  private static final Color OUTLINE = new Color(20, 22, 26, 200);

  private WinrateMistakeDots() {}

  /** Whether a dot at {@code point} would touch a value label (with a small margin). */
  static boolean underLabel(WinrateGraph.GraphPoint point, List<Rectangle> labels) {
    if (labels == null) return false;
    for (Rectangle label : labels) {
      if (label != null
          && new Rectangle(label.x - 8, label.y - 6, label.width + 16, label.height + 12)
              .contains(point.x, point.y)) return true;
    }
    return false;
  }

  private static Color withAlpha(Color color, int alpha) {
    return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
  }

  /** Black's winrate in percent after {@code data}, or NaN when it was not analysed. */
  static double blackWinrate(BoardData data) {
    if (data == null || !data.hasPrimaryAnalysisPayload() || data.winrate < 0) return Double.NaN;
    return data.blackToPlay ? data.winrate : 100 - data.winrate;
  }

  /**
   * How the move that led from {@code before} to {@code after} ranks, judged by what its player
   * lost in winrate (and score, when both positions have a score); empty without analysis.
   */
  static Optional<Rank> rank(BoardData before, BoardData after, Config config) {
    double winrateBefore = blackWinrate(before);
    double winrateAfter = blackWinrate(after);
    if (Double.isNaN(winrateBefore) || Double.isNaN(winrateAfter)) return Optional.empty();
    boolean blackMoved = !after.blackToPlay;
    double sign = blackMoved ? 1 : -1;
    double winrateLoss = sign * (winrateBefore - winrateAfter);
    Optional<Double> scoreLoss = Optional.empty();
    if (before.isKataData && after.isKataData) {
      double scoreBefore = WinrateGraph.blackPerspectiveScoreMean(before);
      double scoreAfter = WinrateGraph.blackPerspectiveScoreMean(after);
      scoreLoss = Optional.of(sign * (scoreBefore - scoreAfter));
    }
    return Optional.of(MoveRankDefinition.classifyLosses(winrateLoss, scoreLoss, config));
  }

  /** Inaccuracy dots are a little see-through, so mistakes and blunders stand out first. */
  static final int INACCURACY_ALPHA = 190;

  /** At most this many inaccuracy dots are shown; with more, only mistakes and blunders are. */
  static final int MAX_INACCURACY_DOTS = 8;

  /** Dot radius for a rank (smaller than the current-move marker), or 0 for no dot. */
  static double radius(Rank rank) {
    switch (rank) {
      case BLUNDER:
        return 4.5;
      case MISTAKE:
        return 3.5;
      case INACCURACY:
        return 2.5;
      default:
        return 0;
    }
  }

  /**
   * Paints a dot on each point of the curve whose move was an inaccuracy or worse. A point only
   * counts when a neighbouring point in the list (either order) is its parent position. The current
   * move gets no dot (its marker is there), nor does a point under a value label.
   */
  static void paint(
      Graphics2D g,
      List<WinrateGraph.GraphPoint> points,
      Config config,
      Object currentNode,
      List<Rectangle> labels) {
    if (points.size() < 2 || config == null) return;
    List<WinrateGraph.GraphPoint> dotted = new ArrayList<>();
    List<Rank> ranks = new ArrayList<>();
    int inaccuracies = 0;
    for (int i = 1; i < points.size(); i++) {
      WinrateGraph.GraphPoint point = points.get(i);
      WinrateGraph.GraphPoint other = points.get(i - 1);
      if (other.node.previous().orElse(null) == point.node) {
        WinrateGraph.GraphPoint swap = point;
        point = other;
        other = swap;
      } else if (point.node.previous().orElse(null) != other.node) {
        continue;
      }
      if (point.node == currentNode || underLabel(point, labels)) continue;
      Optional<Rank> rank = rank(other.node.getData(), point.node.getData(), config);
      if (!rank.isPresent() || radius(rank.get()) <= 0) continue;
      if (rank.get() == Rank.INACCURACY) inaccuracies++;
      dotted.add(point);
      ranks.add(rank.get());
    }
    boolean showInaccuracies = inaccuracies <= MAX_INACCURACY_DOTS;
    Object antialiasing = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
    Stroke stroke = g.getStroke();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setStroke(new BasicStroke(1.1f));
    for (int i = 0; i < dotted.size(); i++) {
      Rank rank = ranks.get(i);
      if (rank == Rank.INACCURACY && !showInaccuracies) continue;
      double r = radius(rank);
      Ellipse2D dot = new Ellipse2D.Double(dotted.get(i).x - r, dotted.get(i).y - r, r * 2, r * 2);
      Color color = rank.color(config.useMorandiColors);
      g.setColor(rank == Rank.INACCURACY ? withAlpha(color, INACCURACY_ALPHA) : color);
      g.fill(dot);
      g.setColor(OUTLINE);
      g.draw(dot);
    }
    g.setStroke(stroke);
    if (antialiasing != null) g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
  }
}
