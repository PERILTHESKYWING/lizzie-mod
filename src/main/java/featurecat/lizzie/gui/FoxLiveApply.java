package featurecat.lizzie.gui;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.SGFParser;

/**
 * Puts a followed Fox game on the board. The first update loads the game and shows its last move;
 * later ones add the new moves to the main line. When you are at the latest move the board steps on
 * to the new ones (the engine follows and the stone sounds once); when you have gone back to study,
 * your position and variations are left as they are.
 */
final class FoxLiveApply {
  private final LizzieFrame frame;
  private final java.util.function.Supplier<BoardHistoryList> history;
  private int lastMoveCount = -1;
  private int lastBoardSize = -1;

  FoxLiveApply(LizzieFrame frame, java.util.function.Supplier<BoardHistoryList> history) {
    this.frame = frame;
    this.history = history;
  }

  /** Call on the event thread with the game so far. */
  void apply(String sgf, int moveCount, int boardSize) {
    boolean reload =
        lastMoveCount < 0
            || boardSize != lastBoardSize
            || boardSize != Board.boardWidth
            // moves taken back: the main line gets shorter, which merging cannot express
            || moveCount < lastMoveCount;
    boolean wasAtEnd = atEndOfMainLine();
    lastMoveCount = moveCount;
    lastBoardSize = boardSize;
    if (reload) {
      frame.loadSgfString(sgf, 0, true, false, frame::lastMove);
      return;
    }
    BoardHistoryList live = SGFParser.parseSgf(sgf, false);
    if (live == null) return;
    int changedFrom = history.get().sync(live);
    if (changedFrom >= 0 && wasAtEnd) {
      frame.lastMove();
    } else {
      frame.refresh();
    }
  }

  /** Forgets the game, so the next update loads afresh. */
  void reset() {
    lastMoveCount = -1;
    lastBoardSize = -1;
  }

  private boolean atEndOfMainLine() {
    BoardHistoryList h = history.get();
    if (h == null) return true;
    var node = h.getCurrentHistoryNode();
    return node.isMainTrunk() && node.next().isEmpty();
  }
}
