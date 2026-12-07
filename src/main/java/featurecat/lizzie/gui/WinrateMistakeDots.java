package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.analysis.MoveRankDefinition;
import featurecat.lizzie.analysis.MoveRankDefinition.Rank;
import featurecat.lizzie.rules.BoardData;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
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

  /** Dot radius for a rank, or 0 for moves that do not get a dot. */
  static int radius(Rank rank) {
    switch (rank) {
      case BLUNDER:
        return 5;
      case MISTAKE:
        return 4;
      case INACCURACY:
        return 3;
      default:
        return 0;
    }
  }

  /**
   * Paints a dot on each point of the curve whose move was an inaccuracy or worse. A point only
   * counts when a neighbouring point in the list (either order) is its parent position.
   */
  static void paint(Graphics2D g, List<WinrateGraph.GraphPoint> points, Config config) {
    if (points.size() < 2 || config == null) return;
    Object antialiasing = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
    Stroke stroke = g.getStroke();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setStroke(new BasicStroke(1.2f));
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
      Optional<Rank> rank = rank(other.node.getData(), point.node.getData(), config);
      int r = rank.map(WinrateMistakeDots::radius).orElse(0);
      if (r <= 0) continue;
      g.setColor(rank.get().color(config.useMorandiColors));
      g.fillOval(point.x - r, point.y - r, r * 2, r * 2);
      g.setColor(OUTLINE);
      g.drawOval(point.x - r, point.y - r, r * 2, r * 2);
    }
    g.setStroke(stroke);
    if (antialiasing != null) g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
  }
}
