package featurecat.lizzie.rules;

import featurecat.lizzie.phoneapp.JsNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The phone's stand-in for a node of the desktop's game tree: a view of the page's own node. The
 * same node always gives the same view, so views can be compared.
 */
public final class BoardHistoryNode {
  private static final Map<Integer, BoardHistoryNode> KNOWN = new HashMap<>();

  private final JsNode node;
  private JsNode.JsAnalysis read;
  private BoardData data;

  /** The last move that is looked at from here on. */
  private final int last;

  /** Whether it belongs to a record of its own, not to the game on the board. */
  private final boolean apart;

  private BoardHistoryNode(JsNode node) {
    this(node, false, Integer.MAX_VALUE);
  }

  private BoardHistoryNode(JsNode node, boolean apart, int last) {
    this.node = node;
    this.apart = apart;
    this.last = last;
  }

  /** The start of a record that is only read, up to a move; nothing of it is remembered. */
  public static BoardHistoryNode apart(JsNode root, int last) {
    return new BoardHistoryNode(root, true, last);
  }

  public static BoardHistoryNode of(JsNode node) {
    if (node == null) return null;
    return KNOWN.computeIfAbsent(JsNode.id(node), id -> new BoardHistoryNode(node));
  }

  /** Another game is on the board; the old one's views are no longer needed. */
  public static void forget() {
    KNOWN.clear();
  }

  public JsNode js() {
    return node;
  }

  public BoardData getData() {
    if (data == null || read != node.getAnalysis()) {
      read = node.getAnalysis();
      data = new BoardData(node);
    }
    return data;
  }

  public Optional<BoardHistoryNode> previous() {
    return Optional.ofNullable(of(node.getParent()));
  }

  public Optional<BoardHistoryNode> next() {
    if (node.getBranches().getLength() == 0 || node.getNumber() >= last) return Optional.empty();
    JsNode next = node.getBranches().get(0);
    return Optional.of(apart ? new BoardHistoryNode(next, true, last) : of(next));
  }

  /** The next move; a record on the phone has no stones that are set up on the way. */
  public Optional<BoardHistoryNode> next(boolean includeDummy) {
    return next();
  }

  public List<BoardHistoryNode> getVariations() {
    List<BoardHistoryNode> all = new ArrayList<>();
    for (int i = 0; i < node.getBranches().getLength(); i++) all.add(of(node.getBranches().get(i)));
    return all;
  }

  public int indexOfNode(BoardHistoryNode child) {
    return getVariations().indexOf(child);
  }

  public boolean isMainTrunk() {
    for (BoardHistoryNode at = this; at.node.getParent() != null; at = of(at.node.getParent())) {
      if (at.node.getParent().getBranches().get(0) != at.node) return false;
    }
    return true;
  }
}
