package featurecat.lizzie.rules;

import featurecat.lizzie.analysis.MoveData;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * Keeps the analysis of the moves after an inserted move. Inserting a move replays every later move
 * as a new node, which used to throw their analysis and comments away, so one forgotten exchange
 * meant analysing the whole game again. The replayed nodes get them back: unchanged where the
 * position is the same, and marked stale ({@link BoardData#isChanged}) where the inserted stone
 * changed it. Stale results are shown until they are redone (by Continue analysis, Re-analyse or
 * live analysis) and are never stored in the analysis cache. Candidates on a point the inserted
 * stones now hold are dropped, and lines are cut before such a point. A node whose side to move
 * changed (a stone of the same colour inserted after it) keeps only its comment: its candidates
 * were the other player's.
 */
public final class InsertedMoveAnalysis {
  private final BoardHistoryNode before;
  private final BoardHistoryNode parent;
  private final int branchIndex;

  private InsertedMoveAnalysis(BoardHistoryNode before, BoardHistoryNode parent) {
    this.before = before;
    this.parent = parent;
    this.branchIndex = before == null || parent == null ? -1 : parent.indexOfNode(before);
  }

  /**
   * Remembers the node that is replayed, before it and the moves after it are: the current node, or
   * at the start of the game its first move (the inserted move then follows that move).
   */
  public static InsertedMoveAnalysis capture(BoardHistoryNode current) {
    if (current == null) return new InsertedMoveAnalysis(null, null);
    if (current.previous().isEmpty())
      return new InsertedMoveAnalysis(current.next().orElse(null), current);
    return new InsertedMoveAnalysis(current, current.previous().get());
  }

  /**
   * Where the replayed node goes among its parent's children: where the old one was, so that the
   * edited line stays the main line when the parent has variations. -1 when unknown.
   */
  public int branchIndex() {
    return branchIndex;
  }

  /**
   * Gives the replayed nodes the old analysis back, once {@code inserted} was played after the
   * replayed copy of the remembered node. Returns how many nodes got analysis back.
   */
  public int restoreAfterInsert(int[] inserted, boolean insertedBlack) {
    if (before == null || parent == null || inserted == null) return 0;
    BoardHistoryNode replayed = childWithSameMove(parent, before.getData());
    if (replayed == null || replayed == before) return 0;
    int restored = restore(before, replayed) ? 1 : 0;
    BoardHistoryNode insertedNode = null;
    for (BoardHistoryNode child : replayed.getVariations()) {
      BoardData data = child.getData();
      if (data != null
          && data.isMoveNode()
          && data.lastMoveColor.isBlack() == insertedBlack
          && sameCoords(data.lastMove, inserted)) insertedNode = child;
    }
    if (insertedNode == null) return restored;
    Deque<BoardHistoryNode[]> pairs = new ArrayDeque<>();
    queueChildren(before, insertedNode, pairs);
    while (!pairs.isEmpty()) {
      BoardHistoryNode[] pair = pairs.pop();
      if (restore(pair[0], pair[1])) restored++;
      queueChildren(pair[0], pair[1], pairs);
    }
    return restored;
  }

  private static void queueChildren(
      BoardHistoryNode old, BoardHistoryNode fresh, Deque<BoardHistoryNode[]> pairs) {
    for (BoardHistoryNode oldChild : old.getVariations()) {
      BoardHistoryNode freshChild = childWithSameMove(fresh, oldChild.getData());
      if (freshChild != null) pairs.push(new BoardHistoryNode[] {oldChild, freshChild});
    }
  }

  private static BoardHistoryNode childWithSameMove(BoardHistoryNode node, BoardData move) {
    for (BoardHistoryNode child : node.getVariations()) {
      if (sameMove(child.getData(), move)) return child;
    }
    return null;
  }

  static boolean sameMove(BoardData a, BoardData b) {
    if (a == null || b == null || a.lastMoveColor == null || b.lastMoveColor == null) return false;
    if (a.lastMoveColor.isBlack() != b.lastMoveColor.isBlack()) return false;
    if (a.isMoveNode() && b.isMoveNode()) return sameCoords(a.lastMove, b.lastMove.orElse(null));
    return a.isPassNode() && b.isPassNode() && a.dummy == b.dummy;
  }

  private static boolean sameCoords(Optional<int[]> move, int[] coords) {
    return move != null
        && move.isPresent()
        && coords != null
        && move.get()[0] == coords[0]
        && move.get()[1] == coords[1];
  }

  /** Copies {@code old}'s analysis and comment onto {@code fresh}; true when analysis came over. */
  static boolean restore(BoardHistoryNode old, BoardHistoryNode fresh) {
    BoardData from = old.getData();
    BoardData to = fresh.getData();
    if (from == null || to == null) return false;
    // The engine's reader thread may be writing the node it analyses at the same moment.
    synchronized (to) {
      if ((to.comment == null || to.comment.isEmpty()) && from.comment != null) {
        to.comment = from.comment;
      }
      if (!hasAnalysis(from) || hasAnalysis(to) || from.blackToPlay != to.blackToPlay) {
        return false;
      }
      to.copyAnalysisPayloadFrom(from);
      if (samePosition(from, to)) return true;
      List<Integer> taken = newlyTakenPoints(from.stones, to.stones);
      boolean hadCandidates = hasCandidates(to.bestMoves);
      boolean hadCandidates2 = hasCandidates(to.bestMoves2);
      to.bestMoves = playable(to.bestMoves, to.stones, taken);
      to.bestMovesOutOfRange = playable(to.bestMovesOutOfRange, to.stones, taken);
      to.bestMoves2 = playable(to.bestMoves2, to.stones, taken);
      to.bestMoves2OutOfRange = playable(to.bestMoves2OutOfRange, to.stones, taken);
      // Where every candidate stood on an inserted stone, nothing worth showing is left.
      if (hadCandidates && !hasCandidates(to.bestMoves)) to.clearPrimaryAnalysisPayloadState();
      if (hadCandidates2 && !hasCandidates(to.bestMoves2)) to.clearSecondaryAnalysisPayloadState();
      if (to.getPlayouts() > 0) to.isChanged = true;
      if (to.getPlayouts2() > 0) to.isChanged2 = true;
      return hasAnalysis(to);
    }
  }

  private static boolean hasCandidates(List<MoveData> moves) {
    return moves != null && !moves.isEmpty();
  }

  private static boolean hasAnalysis(BoardData data) {
    return data.getPlayouts() > 0 || data.getPlayouts2() > 0;
  }

  private static boolean samePosition(BoardData a, BoardData b) {
    if (a.blackToPlay != b.blackToPlay || a.stones == null || b.stones == null) return false;
    if (a.stones.length != b.stones.length) return false;
    // Prisoners count under Japanese rules, so a captured inserted stone still changes the result.
    if (a.blackCaptures != b.blackCaptures || a.whiteCaptures != b.whiteCaptures) return false;
    for (int i = 0; i < a.stones.length; i++) {
      if (color(a.stones[i]) != color(b.stones[i])) return false;
    }
    return true;
  }

  private static int color(Stone stone) {
    return stone == null || stone.isEmpty() ? 0 : stone.isBlack() ? 1 : 2;
  }

  private static List<Integer> newlyTakenPoints(Stone[] before, Stone[] after) {
    List<Integer> taken = new ArrayList<>();
    if (before == null || after == null || before.length != after.length) return taken;
    for (int i = 0; i < after.length; i++) {
      if (color(before[i]) == 0 && color(after[i]) != 0) taken.add(i);
    }
    return taken;
  }

  /** The candidates whose point is still empty, each line cut before a newly taken point. */
  private static List<MoveData> playable(
      List<MoveData> moves, Stone[] stones, List<Integer> taken) {
    if (moves == null || moves.isEmpty()) return moves;
    List<MoveData> kept = new ArrayList<>(moves.size());
    for (MoveData move : moves) {
      int point = pointOf(move == null ? null : move.coordinate, stones);
      if (move == null || (point >= 0 && color(stones[point]) != 0)) continue;
      int cut = cutIndex(move.variation, stones, taken);
      if (cut == 0) continue;
      if (cut < 0) {
        kept.add(move);
        continue;
      }
      MoveData copy = move.shallowCopy();
      copy.variation = new ArrayList<>(move.variation.subList(0, cut));
      copy.pvVisits = prefix(move.pvVisits, cut);
      copy.pvEdgeVisits = prefix(move.pvEdgeVisits, cut);
      kept.add(copy);
    }
    return kept;
  }

  private static int cutIndex(List<String> line, Stone[] stones, List<Integer> taken) {
    if (line == null || taken.isEmpty()) return -1;
    for (int i = 0; i < line.size(); i++) {
      if (taken.contains(pointOf(line.get(i), stones))) return i;
    }
    return -1;
  }

  private static List<String> prefix(List<String> values, int length) {
    return values == null
        ? null
        : new ArrayList<>(values.subList(0, Math.min(length, values.size())));
  }

  private static int pointOf(String coordinate, Stone[] stones) {
    if (coordinate == null || stones == null) return -1;
    Optional<int[]> coords = Board.asCoordinates(coordinate);
    if (coords.isEmpty()) return -1;
    int index = Board.getIndex(coords.get()[0], coords.get()[1]);
    return index >= 0 && index < stones.length ? index : -1;
  }
}
