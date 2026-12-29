package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.gui.ProblemMoveEntry;
import org.junit.jupiter.api.Test;

/** "Go to move N" counts moves, not the stones set up between two of them. */
class GoToMoveNumberTest {
  private static final String SET_UP_IN_THE_MIDDLE =
      "(;SZ[9];B[aa];W[bb];AW[ii];AE[ii];B[cc];W[dd](;B[ee])(;B[ff];W[gg];B[hh]))";

  @Test
  void setUpStonesInTheMiddleAreNoMoves() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open(9)) {
      Lizzie.leelaz = null;
      assertTrue(SGFParser.loadFromString(SET_UP_IN_THE_MIDDLE));
      Board board = env.board();
      for (int from : new int[] {0, 5}) {
        for (int move = 1; move <= 5; move++) {
          board.goToMoveNumber(from);
          board.goToMoveNumber(move);
          assertLastMove(move - 1, board.getHistory());
        }
      }
      board.goToMoveNumber(0);
      assertTrue(board.getHistory().getCurrentHistoryNode().previous().isEmpty());
      board.goToMoveNumber(99);
      assertLastMove(4, board.getHistory());
    }
  }

  @Test
  void aNumberBeyondTheShownBranchGoesToTheMainLine() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open(9)) {
      Lizzie.leelaz = null;
      assertTrue(
          SGFParser.loadFromString(
              "(;SZ[9];B[aa](;W[bb];B[cc];W[dd];B[ee])(;AW[ii];AW[ih];W[ff];B[gg]))"));
      Board board = env.board();
      board.goToMoveNumber(1);
      board.nextVariation(1);
      board.goToMoveNumber(3);
      assertLastMove(6, board.getHistory());

      board.goToMoveNumberBeyondBranch(4);

      assertLastMove(3, board.getHistory());
      board.goToMoveNumberBeyondBranch(5);
      assertLastMove(4, board.getHistory());
    }
  }

  @Test
  void aGameAgainstTheEngineStaysWhereItIs() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open(9)) {
      Lizzie.leelaz = null;
      assertTrue(SGFParser.loadFromString("(;SZ[9];B[aa];W[bb];B[cc];W[dd])"));
      Board board = env.board();
      board.goToMoveNumber(4);
      Lizzie.frame.isPlayingAgainstLeelaz = true;
      board.goToMoveNumber(2);
      Lizzie.frame.isPlayingAgainstLeelaz = false;
      Lizzie.frame.isAnaPlayingAgainstLeelaz = true;
      board.goToMoveNumberBeyondBranch(1);
      assertLastMove(3, board.getHistory());
      Lizzie.frame.isAnaPlayingAgainstLeelaz = false;
      board.goToMoveNumber(2);
      assertLastMove(1, board.getHistory());
    }
  }

  @Test
  void aProblemMoveOpensOnTheMainLineAlsoFromAVariation() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open(9)) {
      Lizzie.leelaz = null;
      assertTrue(
          SGFParser.loadFromString("(;SZ[9];B[aa](;W[bb];B[cc];W[dd];B[ee])(;W[ff];B[gg]))"));
      Board board = env.board();
      board.goToMoveNumber(1);
      board.nextVariation(1);
      Lizzie.frame.jumpToProblemMove(
          new ProblemMoveEntry(true, 5, "E5", 20, 5, true, 100, false, 1));
      assertLastMove(3, board.getHistory());
      assertTrue(board.getHistory().getCurrentHistoryNode().isMainTrunk());
    }
  }

  @Test
  void historyListsWithoutABoardGoToTheSameMove() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open(9)) {
      BoardHistoryList game = SGFParser.parseSgf(SET_UP_IN_THE_MIDDLE, true);
      game.goToMoveNumber(5, false);
      assertLastMove(4, game);
      game.goToMoveNumber(2, false);
      assertLastMove(1, game);
      game.goToMoveNumber(3, false);
      assertLastMove(2, game);
    }
  }

  private static void assertLastMove(int point, BoardHistoryList game) {
    BoardData data = game.getData();
    assertTrue(data.isMoveNode(), "a move, not set-up stones");
    assertArrayEquals(new int[] {point, point}, data.lastMove.orElseThrow());
    assertEquals(data.moveNumber, data.moveMNNumber);
  }
}
