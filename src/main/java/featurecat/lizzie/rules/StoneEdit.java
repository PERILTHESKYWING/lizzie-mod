package featurecat.lizzie.rules;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One change to a stone that is already in the game: taken away, given the other colour, moved, or
 * a forgotten move put in between. Only what comes after the change is played again, on the new
 * stones; every node keeps its comment, marks, set-up stones, place among the variations and, where
 * it still says something, its analysis ({@link InsertedMoveAnalysis#restore}). A later move that
 * can no longer be played is left out and the moves after it stay.
 */
final class StoneEdit {
  enum Change {
    DELETE,
    RECOLOR,
    MOVE
  }

  private final Map<BoardHistoryNode, BoardHistoryNode> replayed = new IdentityHashMap<>();

  private StoneEdit() {}

  /**
   * Changes the stone standing on {@code at} in the position {@code shown}, wherever on the way to
   * it the stone was played or set up. {@code to} is where a moved stone goes.
   *
   * @return the node that shows the same position of the game now, or null when the stone cannot be
   *     changed like that: then the game stays as it is
   */
  static BoardHistoryNode change(BoardHistoryNode shown, int[] at, Change change, int[] to) {
    if (!Board.isValid(at)) return null;
    int index = Board.getIndex(at[0], at[1]);
    Stone stone = shown.getData().stones[index];
    if (stone.isEmpty()) return null;
    if (change == Change.MOVE
        && (!Board.isValid(to) || !shown.getData().stones[Board.getIndex(to[0], to[1])].isEmpty()))
      return null;
    BoardHistoryNode origin = shown;
    while (origin.previous().isPresent()
        && origin.previous().get().getData().stones[index] == stone) {
      origin = origin.previous().get();
    }
    StoneEdit edit = new StoneEdit();
    BoardData data = origin.getData();
    boolean changed =
        data.isMoveNode() && data.isSameCoord(at)
            ? edit.changeMove(origin, change, to)
            : edit.changeSetUp(origin, at, change, to);
    if (!changed) return null;
    return edit.replayed.getOrDefault(shown, shown);
  }

  /**
   * Plays a forgotten move after {@code before}, ahead of everything that follows there.
   *
   * @return the inserted move, or null when it cannot be played there
   */
  static BoardHistoryNode insert(BoardHistoryNode before, int[] at, boolean black) {
    List<BoardHistoryNode> after = new ArrayList<>(before.getVariations());
    boolean blackToPlay = before.getData().blackToPlay;
    before.getVariations().clear();
    BoardHistoryNode inserted = play(before, at, black ? Stone.BLACK : Stone.WHITE);
    if (inserted == before) {
      before.getVariations().addAll(after);
      return null;
    }
    StoneEdit edit = new StoneEdit();
    for (BoardHistoryNode node : after) edit.replay(node, inserted);
    dropAnalysisOfTheOtherPlayer(before, blackToPlay);
    return inserted;
  }

  private boolean changeMove(BoardHistoryNode origin, Change change, int[] to) {
    BoardHistoryNode parent = origin.previous().orElseThrow();
    boolean blackToPlay = parent.getData().blackToPlay;
    int index = parent.indexOfNode(origin);
    List<BoardHistoryNode> siblings = parent.getVariations();
    List<BoardHistoryNode> later = new ArrayList<>(siblings.subList(index + 1, siblings.size()));
    siblings.subList(index, siblings.size()).clear();

    BoardHistoryNode changed = parent;
    if (change != Change.DELETE) {
      BoardData data = origin.getData();
      Stone color = data.lastMoveColor;
      changed =
          play(
              parent,
              change == Change.MOVE ? to : data.lastMove.orElseThrow(),
              change == Change.RECOLOR ? color.opposite() : color);
      if (changed == parent) {
        siblings.add(origin);
        siblings.addAll(later);
        return false;
      }
      keepContent(origin, changed);
    }
    replayed.put(origin, changed);
    for (BoardHistoryNode child : origin.getVariations()) replay(child, changed);
    for (BoardHistoryNode sibling : later) {
      Optional<BoardHistoryNode> same = parent.findDirectChildByMoveIdentity(sibling.getData());
      if (same.isEmpty()) {
        siblings.add(sibling);
        continue;
      }
      replayed.put(sibling, same.get());
      for (BoardHistoryNode child : sibling.getVariations()) replay(child, same.get());
    }
    dropAnalysisOfTheOtherPlayer(parent, blackToPlay);
    return true;
  }

  private boolean changeSetUp(BoardHistoryNode origin, int[] at, Change change, int[] to) {
    BoardData data = origin.getData();
    Stone stone = data.stones[Board.getIndex(at[0], at[1])];
    if (change == Change.MOVE && !data.stones[Board.getIndex(to[0], to[1])].isEmpty()) return false;
    data.stones = data.stones.clone();
    data.zobrist = data.zobrist.clone();
    setStone(data, at, Stone.EMPTY);
    if (change == Change.RECOLOR) setStone(data, at, stone.opposite());
    if (change == Change.MOVE) setStone(data, to, stone);
    if (origin.extraStones != null) {
      origin.extraStones.removeIf(extra -> extra.x == at[0] && extra.y == at[1]);
      if (change == Change.RECOLOR) {
        origin.addExtraStones(at[0], at[1], !stone.isBlack());
      } else if (change == Change.MOVE) {
        origin.addExtraStones(to[0], to[1], stone.isBlack());
      }
    }
    markStale(data);
    List<BoardHistoryNode> after = new ArrayList<>(origin.getVariations());
    origin.getVariations().clear();
    for (BoardHistoryNode node : after) replay(node, origin);
    return true;
  }

  /** Plays {@code from} and everything after it again on top of {@code onto}. */
  private void replay(BoardHistoryNode from, BoardHistoryNode onto) {
    Deque<BoardHistoryNode[]> pending = new ArrayDeque<>();
    pending.push(new BoardHistoryNode[] {from, onto});
    while (!pending.isEmpty()) {
      BoardHistoryNode[] pair = pending.pop();
      BoardHistoryNode old = pair[0];
      BoardHistoryNode fresh = playAgain(old, pair[1]);
      if (fresh != pair[1]) keepContent(old, fresh);
      replayed.put(old, fresh);
      List<BoardHistoryNode> children = old.getVariations();
      for (int i = children.size() - 1; i >= 0; i--) {
        pending.push(new BoardHistoryNode[] {children.get(i), fresh});
      }
    }
  }

  private static BoardHistoryNode playAgain(BoardHistoryNode old, BoardHistoryNode parent) {
    BoardData data = old.getData();
    if (data.isMoveNode()) return play(parent, data.lastMove.orElseThrow(), data.lastMoveColor);
    if (data.isPassNode()) {
      return played(parent, line -> line.pass(data.lastMoveColor, false, data.dummy));
    }
    return setUpAgain(old, parent);
  }

  private static BoardHistoryNode play(BoardHistoryNode parent, int[] at, Stone color) {
    return played(parent, line -> line.place(at[0], at[1], color, false));
  }

  /** The node reached by an action after {@code parent}, or {@code parent} when it is illegal. */
  private static BoardHistoryNode played(
      BoardHistoryNode parent, java.util.function.Consumer<BoardHistoryList> action) {
    BoardHistoryList line = new BoardHistoryList(parent.getData());
    line.setHead(parent);
    BoardHistoryNode.runWithoutGlobalMoveSideEffects(() -> action.accept(line));
    return line.getCurrentHistoryNode();
  }

  /** Stones set up in the middle of a game: the same stones come and go on the new position. */
  private static BoardHistoryNode setUpAgain(BoardHistoryNode old, BoardHistoryNode parent) {
    BoardData before = old.previous().orElseThrow().getData();
    BoardData after = old.getData();
    BoardData base = parent.getData();
    BoardData data = after.clone();
    data.clearAnalysisPayloadState();
    data.stones = base.stones.clone();
    data.zobrist = base.zobrist.clone();
    data.moveNumberList = base.moveNumberList.clone();
    data.moveNumber += base.moveNumber - before.moveNumber;
    data.moveMNNumber += base.moveMNNumber - before.moveMNNumber;
    data.blackCaptures += base.blackCaptures - before.blackCaptures;
    data.whiteCaptures += base.whiteCaptures - before.whiteCaptures;
    for (int index = 0; index < after.stones.length; index++) {
      if (after.stones[index] == before.stones[index]) continue;
      setStone(data, Board.getCoord(index), after.stones[index]);
    }
    BoardHistoryNode fresh = new BoardHistoryNode(data);
    fresh.reparentAsLastVariationOf(parent);
    if (old.hasRemovedStone()) fresh.setRemovedStone();
    if (old.extraStones != null) {
      for (ExtraStones stone : old.extraStones) {
        fresh.addExtraStones(stone.x, stone.y, stone.isBlack);
      }
    }
    return fresh;
  }

  private static void setStone(BoardData data, int[] at, Stone stone) {
    int index = Board.getIndex(at[0], at[1]);
    if (data.stones[index] == stone) return;
    if (!data.stones[index].isEmpty()) {
      data.zobrist.toggleStone(at[0], at[1], data.stones[index]);
      data.moveNumberList[index] = 0;
    }
    data.stones[index] = stone;
    if (!stone.isEmpty()) data.zobrist.toggleStone(at[0], at[1], stone);
  }

  private static void keepContent(BoardHistoryNode old, BoardHistoryNode fresh) {
    if (fresh.getData().getProperties().isEmpty()) {
      fresh.getData().setProperties(old.getData().getProperties());
    }
    InsertedMoveAnalysis.restore(old, fresh);
  }

  private static void markStale(BoardData data) {
    if (data.getPlayouts() > 0) data.isChanged = true;
    if (data.getPlayouts2() > 0) data.isChanged2 = true;
  }

  /** The first move after a position decides who is to play there; candidates are one player's. */
  private static void dropAnalysisOfTheOtherPlayer(BoardHistoryNode node, boolean blackToPlay) {
    if (node.getData().blackToPlay != blackToPlay) node.getData().clearAnalysisPayloadState();
  }
}
