package featurecat.lizzie.analysis;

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
}
