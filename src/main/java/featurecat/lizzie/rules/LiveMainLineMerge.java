package featurecat.lizzie.rules;

import java.util.Arrays;
import java.util.List;

/**
 * Brings a followed live game's new moves into the history that already holds the game, without
 * touching what is there: the analysis, comments and variations of existing nodes stay. Unlike
 * {@link BoardHistoryList#sync}, which makes the history a copy of the incoming one (dropping
 * variations and the analysis of every node it rewrites), this only adds. Where the main line goes
 * another way than the live game (a move tried at the end), the live move becomes the main line and
 * the tried move stays as a variation.
 */
public final class LiveMainLineMerge {
  private LiveMainLineMerge() {}

  /**
   * Adds the main line of {@code live} to {@code local}.
   *
   * @return the move number of the first node added to or moved into the main line, or -1 when the
   *     main line already held every live move
   */
  public static int merge(BoardHistoryList local, BoardHistoryList live) {
    BoardHistoryNode node = local.getStart();
    int changedFrom = -1;
    BoardHistoryNode want = live.getStart().next(true).orElse(null);
    while (want != null) {
      BoardData wanted = want.getData();
      BoardHistoryNode match = null;
      List<BoardHistoryNode> children = node.getVariations();
      for (BoardHistoryNode child : children) {
        if (sameMove(child.getData(), wanted)) {
          match = child;
          break;
        }
      }
      boolean added = match == null;
      if (added) {
        match = new BoardHistoryNode(wanted.clone());
        match.reparentAsLastVariationOf(node);
      }
      if (added || children.get(0) != match) {
        if (changedFrom < 0) changedFrom = wanted.moveNumber;
        while (children.get(0) != match) node.moveChildUp(match);
        dropPlaceholder(node, local.getCurrentHistoryNode());
      }
      node = match;
      want = want.next(true).orElse(null);
    }
    return changedFrom;
  }

  /**
   * A move tried at the end of a game followed online hangs beside a placeholder pass that keeps
   * the main line free. Once the real move is there, the placeholder has done its work.
   */
  private static void dropPlaceholder(BoardHistoryNode node, BoardHistoryNode head) {
    List<BoardHistoryNode> children = node.getVariations();
    for (int i = children.size() - 1; i > 0; i--) {
      if (children.get(i).isEndDummay() && children.get(i) != head) node.deleteChild(i);
    }
  }

  private static boolean sameMove(BoardData a, BoardData b) {
    return a.dummy == b.dummy
        && a.lastMoveColor == b.lastMoveColor
        && a.getNodeKind() == b.getNodeKind()
        && sameLastMove(a, b)
        && Arrays.equals(a.stones, b.stones);
  }

  private static boolean sameLastMove(BoardData a, BoardData b) {
    if (a.lastMove.isPresent() != b.lastMove.isPresent()) return false;
    return a.lastMove.isEmpty() || Arrays.equals(a.lastMove.get(), b.lastMove.get());
  }
}
