package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class QuickAnalysisOrderTest {
  private static BoardHistoryNode node(int moveNumber) {
    BoardData data = BoardData.empty(19, 19);
    data.moveNumber = moveNumber;
    return new BoardHistoryNode(data);
  }

  private static List<BoardHistoryNode> moves(int... numbers) {
    List<BoardHistoryNode> nodes = new ArrayList<>();
    for (int number : numbers) nodes.add(node(number));
    return nodes;
  }

  private static List<Integer> numbers(List<BoardHistoryNode> nodes) {
    List<Integer> numbers = new ArrayList<>();
    for (BoardHistoryNode node : nodes) numbers.add(node.getData().moveNumber);
    return numbers;
  }

  @Test
  void theMoveShownAndTheRestOfTheGameComeFirstThenTheMovesBefore() {
    assertEquals(
        List.of(150, 151, 200, 1, 2, 3, 100),
        numbers(QuickAnalysisOrder.currentFirst(moves(1, 2, 3, 100, 150, 151, 200), node(150))));
  }

  @Test
  void aMoveAlreadyAnalysedStartsFromTheNextOneStillMissing() {
    assertEquals(
        List.of(151, 200, 1, 2),
        numbers(QuickAnalysisOrder.currentFirst(moves(1, 2, 151, 200), node(150))));
  }

  @Test
  void atTheStartOrPastTheEndTheGameKeepsItsOrder() {
    assertEquals(
        List.of(1, 2, 3), numbers(QuickAnalysisOrder.currentFirst(moves(1, 2, 3), node(0))));
    assertEquals(
        List.of(1, 2, 3), numbers(QuickAnalysisOrder.currentFirst(moves(1, 2, 3), node(250))));
    assertEquals(List.of(1, 2, 3), numbers(QuickAnalysisOrder.currentFirst(moves(1, 2, 3), null)));
    assertEquals(List.of(), numbers(QuickAnalysisOrder.currentFirst(moves(), node(5))));
  }
}
