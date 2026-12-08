package featurecat.lizzie.analysis;

import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.ArrayList;
import java.util.List;

/**
 * The order in which a game's positions are sent for background analysis: the position shown and
 * the rest of the game after it first, then the moves before it. The engine works through its queue
 * in that order, so the moves being looked at are analysed first instead of last.
 */
final class QuickAnalysisOrder {
  private QuickAnalysisOrder() {}

  /**
   * {@code mainLine} in game order, starting at the first position at or after {@code current}'s
   * move number and wrapping round to the start. A null {@code current} keeps game order.
   */
  static List<BoardHistoryNode> currentFirst(
      List<BoardHistoryNode> mainLine, BoardHistoryNode current) {
    if (current == null || current.getData() == null) return mainLine;
    int currentMove = current.getData().moveNumber;
    int split = 0;
    while (split < mainLine.size() && mainLine.get(split).getData().moveNumber < currentMove) {
      split++;
    }
    List<BoardHistoryNode> ordered = new ArrayList<>(mainLine.size());
    ordered.addAll(mainLine.subList(split, mainLine.size()));
    ordered.addAll(mainLine.subList(0, split));
    return ordered;
  }
}
