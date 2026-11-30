package featurecat.lizzie.analysis;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import java.util.List;

/**
 * The komi and rules an analysis request was sent with. A komi or rule change marks analysed moves
 * stale ({@link BoardData#isChanged}) so that Re-analyse redoes them. A new result makes its move
 * fresh again only when it was computed with the komi and rules that hold now: a result of a
 * request sent before a change stays stale, and every other one is not redone again and again.
 */
record AnalysisSettingsStamp(String komi, String rules) {
  static AnalysisSettingsStamp of(Board board, String rulesSignature) {
    BoardHistoryList history = board == null ? null : board.getHistory();
    String komi =
        history == null || history.getGameInfo() == null
            ? ""
            : Double.toString(history.getGameInfo().getKomi());
    return new AnalysisSettingsStamp(komi, rulesSignature);
  }

  /** Clears the stale mark once {@code data} holds {@code adopted}, sent with {@code sent}. */
  static void markFreshIfUnchanged(
      AnalysisSettingsStamp sent,
      BoardData data,
      List<MoveData> adopted,
      Board board,
      String rulesSignature) {
    if (sent != null && data.bestMoves == adopted && sent.equals(of(board, rulesSignature))) {
      data.isChanged = false;
    }
  }
}
