package featurecat.lizzie.rules;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * The variations that branch off a game's main line (the first child at every fork), and the
 * removal of all of them at once, so only the main line is left.
 */
public final class SideBranches {
  private SideBranches() {}

  /** How much {@link #removeAll} would delete. */
  public record Count(int branches, int moves) {
    public boolean isEmpty() {
      return branches == 0;
    }
  }

  /**
   * Counts every branch off the main line, nested ones included (each fork adds one per extra
   * child), and the moves in them. End-of-line placeholder nodes are not moves.
   */
  public static Count count(BoardHistoryNode root) {
    int branches = 0;
    int moves = 0;
    Deque<BoardHistoryNode> offMainLine = new ArrayDeque<>();
    for (BoardHistoryNode node = root; node != null; node = mainLineChild(node)) {
      List<BoardHistoryNode> children = node.variations;
      for (int i = 1; i < children.size(); i++) offMainLine.push(children.get(i));
    }
    branches += offMainLine.size();
    while (!offMainLine.isEmpty()) {
      BoardHistoryNode node = offMainLine.pop();
      if (!node.getData().dummy) moves++;
      List<BoardHistoryNode> children = node.variations;
      branches += Math.max(0, children.size() - 1);
      for (BoardHistoryNode child : children) offMainLine.push(child);
    }
    return new Count(branches, moves);
  }

  /**
   * The node itself when it is on the main line, otherwise the main-line node that its branch
   * leaves from: the closest position that survives {@link #removeAll}.
   */
  public static BoardHistoryNode mainLineAncestor(BoardHistoryNode node) {
    BoardHistoryNode anchor = node;
    BoardHistoryNode child = node;
    for (Optional<BoardHistoryNode> parent = node.previous();
        parent.isPresent();
        parent = parent.get().previous()) {
      if (mainLineChild(parent.get()) != child) anchor = parent.get();
      child = parent.get();
    }
    return anchor;
  }

  /**
   * Removes every branch off the main line. A placeholder that only held a line's end open for
   * those branches goes with them.
   *
   * @return the number of branches removed where they leave the main line
   */
  public static int removeAll(BoardHistoryNode root) {
    int removed = 0;
    for (BoardHistoryNode node = root; node != null; node = mainLineChild(node)) {
      List<BoardHistoryNode> children = node.variations;
      if (children.size() > 1) {
        removed += children.size() - 1;
        children.subList(1, children.size()).clear();
        if (children.get(0).isEndDummay()) children.clear();
      }
    }
    return removed;
  }

  /**
   * Deletes every branch off the main line of the board's game. The current position moves to the
   * main line first, and Undo delete (Edit menu, right-click menu) brings the branches and the
   * position back.
   *
   * @return false when the board could not leave the current branch; nothing is deleted then
   */
  public static boolean keepMainLine(Board board) {
    BoardHistoryList history = board.getHistory();
    BoardHistoryNode current = history.getCurrentHistoryNode();
    BoardHistoryNode anchor = mainLineAncestor(current);
    board.saveListForEdit();
    if (anchor != current) board.moveToAnyPosition(anchor);
    synchronized (board) {
      if (board.getHistory() != history || history.getCurrentHistoryNode() != anchor) {
        return false;
      }
      removeAll(history.getStart());
    }
    board.clearNodeInfo(history.getStart());
    board.setMovelistAll();
    return true;
  }

  private static BoardHistoryNode mainLineChild(BoardHistoryNode node) {
    return node.variations.isEmpty() ? null : node.variations.get(0);
  }
}
