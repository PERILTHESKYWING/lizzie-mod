package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.NodeInfo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** What the tables of the Move list hold: the moves of one line as one engine saw them. */
final class MoveListRows {
  enum Column {
    COLOR,
    MOVE,
    POINT,
    WIN_LOSS,
    SCORE_LOSS,
    WIN,
    BEST_WIN,
    SCORE,
    BEST_SCORE,
    PREVIOUS_VISITS,
    VISITS,
    MATCH
  }

  /** The columns of the table with everything. */
  static final List<Column> DETAILS = List.of(Column.values());

  static final List<Column> DETAILS_WITHOUT_SCORE =
      List.of(
          Column.COLOR,
          Column.MOVE,
          Column.POINT,
          Column.WIN_LOSS,
          Column.WIN,
          Column.BEST_WIN,
          Column.PREVIOUS_VISITS,
          Column.VISITS,
          Column.MATCH);

  /** The columns of the two tables of one player each. */
  static final List<Column> PLAYER =
      List.of(Column.MOVE, Column.POINT, Column.WIN_LOSS, Column.SCORE_LOSS, Column.MATCH);

  static final List<Column> PLAYER_WITHOUT_SCORE =
      List.of(Column.MOVE, Column.POINT, Column.WIN_LOSS, Column.MATCH);

  private MoveListRows() {}

  /** What is known about the move played after {@code node}. */
  static NodeInfo info(BoardHistoryNode node, boolean mainLine, boolean firstEngine) {
    if (firstEngine) return mainLine ? node.nodeInfoMain : node.nodeInfo;
    return mainLine ? node.nodeInfoMain2 : node.nodeInfo2;
  }

  /** The analysed moves of the line that ends with {@code end}, the last one first. */
  static ArrayList<NodeInfo> of(
      BoardHistoryNode end, boolean mainLine, boolean firstEngine, Predicate<NodeInfo> wanted) {
    ArrayList<NodeInfo> rows = new ArrayList<>();
    BoardHistoryNode node = end;
    while (node.previous().isPresent()) {
      node = node.previous().get();
      NodeInfo info = info(node, mainLine, firstEngine);
      if (info.analyzed && wanted.test(info)) rows.add(info);
    }
    return rows;
  }

  /**
   * The order of a column as its cells read: moves and colours from the first on, numbers from the
   * largest on; {@code turned} is the other way round. {@code bySize} puts the largest changes
   * first whether they were losses or gains.
   */
  static Comparator<NodeInfo> order(
      List<Column> columns, int column, boolean turned, boolean bySize) {
    if (column < 0 || column >= columns.size()) return (a, b) -> 0;
    Comparator<NodeInfo> order =
        switch (columns.get(column)) {
          case COLOR -> Comparator.comparing((NodeInfo info) -> !info.isBlack);
          case MOVE -> Comparator.comparingInt((NodeInfo info) -> info.moveNum);
          case POINT -> (a, b) -> 0;
          case WIN_LOSS -> falling(info -> bySize ? Math.abs(info.diffWinrate) : info.diffWinrate);
          case SCORE_LOSS ->
              falling(info -> bySize ? Math.abs(info.scoreMeanDiff) : info.scoreMeanDiff);
          case WIN -> falling(info -> info.winrate);
          case BEST_WIN -> falling(info -> info.winrate - info.diffWinrate);
          case SCORE -> falling(info -> -info.scoreLead);
          case BEST_SCORE -> falling(info -> -info.scoreLead - info.scoreMeanDiff);
          case PREVIOUS_VISITS -> falling(info -> info.previousPlayouts);
          case VISITS -> falling(info -> info.playouts);
          case MATCH -> falling(info -> info.percentsMatch);
        };
    return turned ? order.reversed() : order;
  }

  private static Comparator<NodeInfo> falling(ToDoubleFunction<NodeInfo> value) {
    return Comparator.comparingDouble(value).reversed();
  }

  /** The position after move {@code moveNumber} on the line through {@code node}, or its end. */
  static BoardHistoryNode at(BoardHistoryNode node, int moveNumber) {
    while (node.getData().moveNumber > moveNumber && node.previous().isPresent())
      node = node.previous().get();
    while (node.getData().moveNumber < moveNumber && node.next().isPresent())
      node = node.next().get();
    return node;
  }
}
