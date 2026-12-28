package featurecat.lizzie.study;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.List;
import java.util.Optional;

/**
 * The positions of a game where one move decides: the best move is far better than any other, and
 * it is not one everybody plays without thinking, such as taking back a stone.
 */
public final class CriticalMoments {
  /** The best move is at least this many points better than the second. */
  static final double GAP = 3.0;

  /** ... and takes at least this much more of the win, so that it matters. */
  static final double WINRATE_GAP = 0.05;

  /** KataGo's instinct plays the move at least this often: nothing to think about. */
  static final double OBVIOUS = 70;

  /** A second move tried less often than this has no reliable score, in a search worth the name. */
  private static final int LOOKED = 4;

  /** ... and in a quick look at the game, where the moves KataGo doubts get a try or two. */
  private static final int LOOKED_QUICKLY = 2;

  private static final int QUICK = 100;

  /** A critical position and the points its move is worth over the next best. */
  public record Moment(BoardHistoryNode node, double gap) {}

  private CriticalMoments() {}

  /** The next critical position of the main line after {@code from}, or before it. */
  public static Optional<Moment> next(BoardHistoryNode from, boolean forward) {
    BoardHistoryNode node = from;
    while (node != null && !node.isMainTrunk()) node = node.previous().orElse(null);
    while (node != null) {
      node = (forward ? node.next() : node.previous()).orElse(null);
      if (node == null) return Optional.empty();
      double gap = gap(node.getData());
      if (gap > 0) return Optional.of(new Moment(node, gap));
    }
    return Optional.empty();
  }

  /** Whether the main line goes on that way without a single analysed position to judge. */
  public static boolean isUnknown(BoardHistoryNode from, boolean forward) {
    BoardHistoryNode node = from;
    while (node != null && !node.isMainTrunk()) node = node.previous().orElse(null);
    if (node == null) return false;
    node = (forward ? node.next() : node.previous()).orElse(null);
    boolean any = node != null;
    while (node != null) {
      if (GameMoves.outlook(node) != null) return false;
      node = (forward ? node.next() : node.previous()).orElse(null);
    }
    return any;
  }

  /** The points the one right move at {@code node} is worth over the next best, or 0. */
  public static double points(BoardHistoryNode node) {
    return gap(node.getData());
  }

  /** The points between the best and the second move of a critical position, else 0. */
  static double gap(BoardData data) {
    List<MoveData> moves = data.bestMoves;
    if (!data.isKataData || moves == null || moves.size() < 2) return 0;
    MoveData best = null;
    for (MoveData move : moves) if (best == null || move.order < best.order) best = move;
    if (best.policy >= OBVIOUS) return 0;
    double sign = best.scoreMeanIsBlackPerspective && !data.blackToPlay ? -1 : 1;
    double score = Double.NEGATIVE_INFINITY;
    double winrate = 0;
    int looked = best.playouts < QUICK ? LOOKED_QUICKLY : LOOKED;
    for (MoveData move : moves) {
      if (move == best || move.playouts < looked || !Double.isFinite(move.scoreMean)) continue;
      score = Math.max(score, sign * move.scoreMean);
      winrate = Math.max(winrate, move.winrate / 100);
    }
    double gap = sign * best.scoreMean - score;
    return Double.isFinite(gap) && gap >= GAP && best.winrate / 100 - winrate >= WINRATE_GAP
        ? gap
        : 0;
  }
}
