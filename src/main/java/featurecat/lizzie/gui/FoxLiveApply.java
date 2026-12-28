package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.LiveMainLineMerge;
import featurecat.lizzie.rules.SGFParser;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Puts a followed Fox game on the board. The first update loads the game and shows its last move;
 * later ones add the new moves to the main line. When you are at the latest move the board steps on
 * to the new ones (the engine follows and the stone sounds once); when you have gone back to study,
 * your position, variations and analysis are left as they are, also when moves are taken back: the
 * moves played instead then become the main line. Once another game is on the board (a file opened,
 * a new game, another live sync) it is never written to.
 */
final class FoxLiveApply {
  private final LizzieFrame frame;
  private final Supplier<BoardHistoryList> history;
  private final Function<String, BoardHistoryList> parser;

  /** The history the game was loaded into; null until a load has finished. */
  private BoardHistoryList liveHistory;

  private int lastMoveCount = -1;
  private int lastBoardSize = -1;
  private String lastStart = "";

  FoxLiveApply(LizzieFrame frame, Supplier<BoardHistoryList> history) {
    this(frame, history, sgf -> SGFParser.parseSgf(sgf, false));
  }

  FoxLiveApply(
      LizzieFrame frame,
      Supplier<BoardHistoryList> history,
      Function<String, BoardHistoryList> parser) {
    this.frame = frame;
    this.history = history;
    this.parser = parser;
  }

  /**
   * Call on the event thread with the game so far.
   *
   * @return false when the board shows another game now; it was left alone
   */
  boolean apply(String sgf, int moveCount, int boardSize) {
    if (showsOtherGame()) return false;
    BoardHistoryList current = history.get();
    String start = start(sgf);
    boolean takenBack = moveCount < lastMoveCount;
    boolean reload =
        liveHistory == null
            || boardSize != lastBoardSize
            // the players sat down after we came in, or another game began in the same room
            || !start.equals(lastStart)
            // the main line gets shorter, which merging cannot express
            || takenBack && (moveCount == 0 || atEndOfMainLine(current));
    lastMoveCount = moveCount;
    lastBoardSize = boardSize;
    lastStart = start;
    if (reload) {
      liveHistory = null;
      frame.loadSgfString(
          sgf,
          0,
          true,
          false,
          () -> {
            liveHistory = history.get();
            frame.lastMove();
          });
      return true;
    }
    boolean wasAtEnd = atEndOfMainLine(current);
    BoardHistoryList live = parser.apply(sgf);
    if (live == null) return true;
    int changedFrom = LiveMainLineMerge.merge(current, live);
    String result = live.getGameInfo().getResult();
    if (!result.isBlank() && !result.equals(current.getGameInfo().getResult())) {
      current.getGameInfo().setResultNoUI(result);
      frame.setResult(result);
    }
    if (changedFrom >= 0 && wasAtEnd) {
      frame.lastMove();
    } else {
      frame.refresh();
    }
    return true;
  }

  /** Whether the board has left the followed game: a file was opened, a new game started. */
  boolean showsOtherGame() {
    return liveHistory != null && history.get() != liveHistory;
  }

  /** What stands before the first move, without the result. */
  private static String start(String sgf) {
    return sgf.split(";[BW]\\[", 2)[0].replaceFirst("RE\\[[^]]*]", "");
  }

  /** Forgets the game, so the next update loads afresh. */
  void reset() {
    liveHistory = null;
    lastMoveCount = -1;
    lastBoardSize = -1;
    lastStart = "";
  }

  private static boolean atEndOfMainLine(BoardHistoryList h) {
    if (h == null) return true;
    var node = h.getCurrentHistoryNode();
    return node.isMainTrunk() && node.next().isEmpty();
  }
}
