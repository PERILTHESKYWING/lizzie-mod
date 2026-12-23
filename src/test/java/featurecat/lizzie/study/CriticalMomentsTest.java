package featurecat.lizzie.study;

import static featurecat.lizzie.study.GameMovesTest.analyse;
import static featurecat.lizzie.study.GameMovesTest.candidate;
import static featurecat.lizzie.study.GameMovesTest.move;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import org.junit.jupiter.api.Test;

class CriticalMomentsTest {
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private final BoardHistoryNode first = root.add(move(15, 3, true, 1));
  private final BoardHistoryNode second = first.add(move(3, 15, false, 2));
  private final BoardHistoryNode third = second.add(move(2, 16, true, 3));

  /** One move worth {@code gap} points and 20% more than the second. */
  private static void critical(BoardHistoryNode node, double gap) {
    analyse(
        node,
        500,
        60,
        3,
        candidate("D4", 0, 300, 60, 3),
        candidate("Q16", 1, 100, 40, 3 - gap),
        candidate("A1", 2, 2, 59, 2.9));
  }

  @Test
  void stepsFromOneCriticalPositionToTheNextAndBack() {
    critical(first, 6);
    critical(second, 2);
    critical(third, 9);
    CriticalMoments.Moment moment = CriticalMoments.next(root, true).orElseThrow();
    assertSame(first, moment.node());
    assertEquals(6, moment.gap(), 1e-9);
    assertSame(third, CriticalMoments.next(first, true).orElseThrow().node(), "2 points is no gap");
    assertTrue(CriticalMoments.next(third, true).isEmpty());
    assertSame(first, CriticalMoments.next(third, false).orElseThrow().node());
    assertTrue(CriticalMoments.next(first, false).isEmpty());
  }

  @Test
  void fromAVariationTheSearchGoesOnWhereItLeftTheGame() {
    critical(first, 6);
    critical(third, 9);
    BoardHistoryNode branch = move(9, 9, true, 3);
    second.getVariations().add(branch);
    second.setPreviousForChild(branch);
    assertSame(third, CriticalMoments.next(branch, true).orElseThrow().node());
    assertSame(first, CriticalMoments.next(branch, false).orElseThrow().node());
  }

  @Test
  void aMoveEverybodyPlaysIsNotCritical() {
    critical(first, 12);
    first.getData().bestMoves.get(0).policy = 92;
    assertEquals(0, CriticalMoments.gap(first.getData()), "taking back a stone");
    first.getData().bestMoves.get(0).policy = 20;
    assertEquals(12, CriticalMoments.gap(first.getData()), 1e-9);
  }

  @Test
  void pointsThatDoNotChangeTheGameAreNotCritical() {
    analyse(
        first,
        500,
        99,
        40,
        candidate("D4", 0, 300, 99, 40),
        candidate("Q16", 1, 100, 98, 30));
    assertEquals(0, CriticalMoments.gap(first.getData()));
  }

  @Test
  void scoresFromBlacksSideAreTurnedForWhite() {
    BoardData data = first.getData();
    analyse(first, 500, 60, -3, candidate("D4", 0, 300, 60, -3), candidate("Q16", 1, 90, 40, 3));
    for (var m : data.bestMoves) m.scoreMeanIsBlackPerspective = true;
    assertEquals(6, CriticalMoments.gap(data), 1e-9);
  }
}
