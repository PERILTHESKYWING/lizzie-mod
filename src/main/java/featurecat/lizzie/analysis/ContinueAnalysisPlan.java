package featurecat.lizzie.analysis;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What Continue analysis works on: the main-line positions that have no result yet, a result made
 * before the game changed (stale, {@link BoardData#isChanged}: every move after an inserted one, or
 * every move after a komi or rule change), or far fewer visits than the rest of the game. They are
 * analysed to the depth the rest of the game already has (the median of its visits), so they read
 * like the others. Up-to-date results, such as the moves before an inserted one, are kept.
 */
public final class ContinueAnalysisPlan {
  private final List<BoardHistoryNode> positions;
  private final int visits;

  private ContinueAnalysisPlan(List<BoardHistoryNode> positions, int visits) {
    this.positions = Collections.unmodifiableList(positions);
    this.visits = visits;
  }

  /**
   * Picks the positions of the game starting at {@code root}. {@code fallbackVisits} is the depth
   * used when nothing has been analysed yet.
   */
  public static ContinueAnalysisPlan of(BoardHistoryNode root, int fallbackVisits) {
    List<BoardHistoryNode> mainLine = WholeGameAnalysisPlan.mainLinePositions(root);
    List<Integer> depths = new ArrayList<>();
    for (BoardHistoryNode node : mainLine) {
      BoardData data = node.getData();
      if (data != null && data.hasDisplayablePrimaryAnalysis()) depths.add(data.getPlayouts());
    }
    int typical = median(depths);
    List<BoardHistoryNode> work = new ArrayList<>();
    for (BoardHistoryNode node : mainLine) {
      if (needsAnalysis(node.getData(), typical)) work.add(node);
    }
    return new ContinueAnalysisPlan(work, clamp(typical > 0 ? typical : fallbackVisits));
  }

  /** No result yet, a stale one, or less than half the visits the rest of the game has. */
  static boolean needsAnalysis(BoardData data, int typicalVisits) {
    if (data == null || data.isChanged || !data.hasDisplayablePrimaryAnalysis()) return true;
    return (long) data.getPlayouts() * 2 < typicalVisits;
  }

  static int median(List<Integer> values) {
    if (values.isEmpty()) return 0;
    List<Integer> sorted = new ArrayList<>(values);
    Collections.sort(sorted);
    return sorted.get(sorted.size() / 2);
  }

  private static int clamp(int visits) {
    return Math.max(
        WholeGameAnalysisOptions.MINIMUM_VISITS,
        Math.min(WholeGameAnalysisOptions.MAXIMUM_VISITS, visits));
  }

  /** The positions to analyse, in main-line order. */
  public List<BoardHistoryNode> positions() {
    return positions;
  }

  /** Visits per position. */
  public int visits() {
    return visits;
  }

  public boolean isEmpty() {
    return positions.isEmpty();
  }

  /**
   * The whole-game analysis plan that runs it at {@code deepVisits} (the depth shown in the dialog,
   * which starts at {@link #visits()}), guarded against changes to the main line.
   */
  public WholeGameAnalysisPlan wholeGamePlan(BoardHistoryNode root, int deepVisits) {
    return WholeGameAnalysisPlan.forPositions(
        root, positions, WholeGameAnalysisPlan.DEFAULT_BASELINE_VISITS, deepVisits);
  }
}
