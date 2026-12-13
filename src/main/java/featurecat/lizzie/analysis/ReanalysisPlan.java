package featurecat.lizzie.analysis;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;

/** What Re-analyse (lightning analysis of the whole game, Ctrl+B) would send right now. */
public final class ReanalysisPlan {
  private ReanalysisPlan() {}

  /**
   * The main-line moves from {@code start} that Re-analyse would analyse: stale ones (analysed
   * before a komi or rule change or an inserted move) and ones short of the lightning visits. It
   * uses the same test as the request itself ({@link AnalysisEngine#shouldAnalyzeNode}).
   */
  public static int movesToRedo(BoardHistoryNode start) {
    int target = AnalysisEngine.targetAnalysisVisits();
    int count = 0;
    for (BoardHistoryNode node = start; node != null; node = node.next().orElse(null)) {
      if (AnalysisEngine.shouldAnalyzeNode(node, target)) count++;
    }
    return count;
  }

  /**
   * Marks the analysed main-line moves that Re-analyse sends as stale, so that it analyses every
   * one of them again. Nodes it never sends (the root, setup nodes) are left as they are: marked,
   * they would stay stale. Returns how many moves it will send.
   */
  public static int markAllToRedo(BoardHistoryNode start) {
    int target = AnalysisEngine.targetAnalysisVisits();
    int count = 0;
    for (BoardHistoryNode node = start; node != null; node = node.next().orElse(null)) {
      BoardData data = node.getData();
      if (data == null) continue;
      boolean wasStale = data.isChanged;
      if (data.getPlayouts() > 0) data.isChanged = true;
      if (AnalysisEngine.shouldAnalyzeNode(node, target)) count++;
      else data.isChanged = wasStale;
    }
    return count;
  }
}
