package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Continue analysis picks only what is missing and analyses it like the rest of the game. */
class ContinueAnalysisPlanTest {
  private static final int BOARD_SIZE = 3;
  private static final int BOARD_AREA = BOARD_SIZE * BOARD_SIZE;

  @Test
  void picksOnlyPositionsWithoutResultsAtTheDepthOfTheRest() {
    List<BoardHistoryNode> game = game(6);
    for (int i = 0; i < game.size(); i++) {
      if (i != 3) analyse(game.get(i), i == 5 ? 3000 : 1000);
    }

    ContinueAnalysisPlan plan = ContinueAnalysisPlan.of(game.get(0), 10_000);

    assertEquals(List.of(game.get(3)), plan.positions(), "only the inserted move");
    assertEquals(1000, plan.visits(), "the median depth of the analysed positions");
    assertFalse(plan.isEmpty());
  }

  @Test
  void shallowAndStaleResultsAreRedoneButSlightlyShallowerOnesAreKept() {
    List<BoardHistoryNode> game = game(5);
    for (BoardHistoryNode node : game) analyse(node, 2000);
    analyse(game.get(1), 120); // glanced at with the live engine
    analyse(game.get(2), 1500); // a little shallower: kept
    game.get(4).getData().isChanged = true; // analysed before a move was inserted: redone

    ContinueAnalysisPlan plan = ContinueAnalysisPlan.of(game.get(0), 500);

    assertEquals(List.of(game.get(1), game.get(4)), plan.positions());
    assertEquals(2000, plan.visits());
  }

  @Test
  void aContinueStoppedAfterItsQuickPassStillFindsEveryMoveAfterTheChange() {
    List<BoardHistoryNode> game = game(10);
    for (BoardHistoryNode node : game) analyse(node, 500);
    game.get(2).getData().clearAnalysisPayloadState(); // the inserted move
    for (BoardHistoryNode node : game.subList(3, game.size())) node.getData().isChanged = true;
    BoardHistoryNode root = game.get(0);
    ContinueAnalysisPlan picked = ContinueAnalysisPlan.of(root, 500);
    WholeGameAnalysisPlan session = picked.wholeGamePlan(root, picked.visits());

    // The quick pass, then a stop before the deep pass.
    for (BoardHistoryNode node : session.positionsMissingAnalysis(32, false)) analyse(node, 32);

    assertEquals(picked.positions(), ContinueAnalysisPlan.of(root, 500).positions());
    assertEquals(500, ContinueAnalysisPlan.of(root, 500).visits());
  }

  @Test
  void anUnanalysedGameIsAnalysedWholeAtTheFallbackDepthWithinTheAllowedRange() {
    List<BoardHistoryNode> game = game(3);

    assertEquals(game, ContinueAnalysisPlan.of(game.get(0), 3000).positions());
    assertEquals(3000, ContinueAnalysisPlan.of(game.get(0), 3000).visits());
    assertEquals(
        WholeGameAnalysisOptions.MINIMUM_VISITS, ContinueAnalysisPlan.of(game.get(0), 0).visits());
  }

  @Test
  void quickAnalysisDepthIsRaisedToTheDeepAnalysisMinimum() {
    List<BoardHistoryNode> game = game(4);
    for (BoardHistoryNode node : game) analyse(node, 32);
    game.get(2).getData().clearAnalysisPayloadState();

    ContinueAnalysisPlan plan = ContinueAnalysisPlan.of(game.get(0), 1000);

    assertEquals(List.of(game.get(2)), plan.positions());
    assertEquals(WholeGameAnalysisOptions.MINIMUM_VISITS, plan.visits());
  }

  @Test
  void aFullyAnalysedGameHasNothingToContinue() {
    List<BoardHistoryNode> game = game(4);
    for (BoardHistoryNode node : game) analyse(node, 800);

    assertTrue(ContinueAnalysisPlan.of(game.get(0), 1000).isEmpty());
  }

  @Test
  void theSessionPlanWorksOnThePickedPositionsButGuardsTheWholeMainLine() {
    List<BoardHistoryNode> game = game(5);
    for (int i = 0; i < game.size(); i++) {
      if (i != 2 && i != 4) analyse(game.get(i), 700);
    }
    BoardHistoryNode root = game.get(0);

    ContinueAnalysisPlan picked = ContinueAnalysisPlan.of(root, 1000);
    WholeGameAnalysisPlan plan = picked.wholeGamePlan(root, picked.visits());

    assertEquals(List.of(game.get(2), game.get(4)), plan.positions());
    assertEquals(2, plan.positionCount());
    assertEquals(5, plan.moveCount(), "the main line still counts every move");
    assertEquals(700, plan.deepVisits());
    assertEquals(List.of(game.get(2), game.get(4)), plan.positionsMissingAnalysis(700, false));
    assertEquals(0, plan.completedAtLeast(700));
    assertTrue(plan.stillMatches(root));
    assertEquals(900, picked.wholeGamePlan(root, 900).deepVisits(), "the dialog's depth is used");
    game.get(5).add(new BoardHistoryNode(moveData(Stone.WHITE, 6, 7)));
    assertFalse(plan.stillMatches(root), "a move added to the main line stops it");
  }

  @Test
  void medianOfAnEvenListTakesTheUpperMiddle() {
    assertEquals(0, ContinueAnalysisPlan.median(List.of()));
    assertEquals(30, ContinueAnalysisPlan.median(Arrays.asList(40, 10, 30, 20)));
  }

  /** The root and {@code moves} moves on a 3x3 board. */
  private static List<BoardHistoryNode> game(int moves) {
    List<BoardHistoryNode> nodes = new ArrayList<>();
    BoardHistoryNode node = new BoardHistoryNode(BoardData.empty(BOARD_SIZE, BOARD_SIZE));
    nodes.add(node);
    for (int i = 1; i <= moves; i++) {
      node = node.add(new BoardHistoryNode(moveData(i % 2 == 1 ? Stone.BLACK : Stone.WHITE, i, i)));
      nodes.add(node);
    }
    return nodes;
  }

  private static void analyse(BoardHistoryNode node, int visits) {
    MoveData move = new MoveData();
    move.coordinate = "B2";
    move.playouts = visits;
    move.winrate = 50.0;
    move.variation = List.of("B2");
    BoardData data = node.getData();
    data.setPlayouts(visits);
    data.winrate = 50.0;
    data.bestMoves = List.of(move);
  }

  private static BoardData moveData(Stone color, int moveNumber, int point) {
    Stone[] stones = new Stone[BOARD_AREA];
    Arrays.fill(stones, Stone.EMPTY);
    stones[point % BOARD_AREA] = color;
    return BoardData.move(
        stones,
        new int[] {point % BOARD_SIZE, (point / BOARD_SIZE) % BOARD_SIZE},
        color,
        color == Stone.WHITE,
        new Zobrist(),
        moveNumber,
        new int[BOARD_AREA],
        0,
        0,
        50.0,
        0);
  }
}
