package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Undo delete / Redo delete on a real board: many steps, and nothing lost when none is left. */
class EditUndoBoardTest {
  @Test
  void cancellingDeleteBranchStaysAtTheMoveShown() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(
          SGFParser.loadFromStringforedit(
              "(;SZ[5];B[aa](;W[bb];B[cc])(;W[dd](;B[ab];W[ac])(;B[ba];W[ca])))"));
      Board board =
          new Board() {
            @Override
            public void clearAfterMove() {}

            @Override
            public void deleteMove() {} // the question was answered with Cancel
          };
      board.setHistory(Lizzie.board.getHistory());
      Lizzie.board = board;
      BoardHistoryNode fork = board.getHistory().getStart().childAtDepth(1).getVariation(1).get();
      BoardHistoryNode shown = fork.getVariation(1).get().next().get(); // W[ca]
      board.moveToAnyPosition(shown);

      board.deleteBranch();

      assertEquals(shown, board.getHistory().getCurrentHistoryNode());
      awaitMoveListRefresh(board);
    }
  }

  private static final int SIZE = 5;
  private static final String GAME = "(;SZ[5];B[aa](;W[bb];B[cc](;W[dd])(;W[ee]))(;W[ab];B[ac]))";

  private static int nodes(BoardHistoryNode node) {
    int count = 1;
    for (BoardHistoryNode child : node.getVariations()) count += nodes(child);
    return count;
  }

  private static int nodes(Board board) {
    return nodes(board.getHistory().getStart());
  }

  @Test
  void undoGoesBackThroughEveryDeleteAndRedoForwardAgain() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit(GAME));
      Board board = Lizzie.board;
      int full = nodes(board);
      board.goToMoveNumber(4);
      board.deleteMoveNoHint(); // W[dd], the last main-line move
      int afterFirst = nodes(board);
      board.goToMoveNumber(3);
      board.deleteMoveNoHint(); // B[cc] and the moves after it
      int afterSecond = nodes(board);
      assertTrue(full > afterFirst && afterFirst > afterSecond);

      assertTrue(board.cleanedit());
      assertEquals(afterFirst, nodes(board));
      assertTrue(board.cleanedit(), "a second undo keeps going back instead of redoing");
      assertEquals(full, nodes(board));
      assertFalse(board.canUndoEdit());

      assertTrue(board.reedit());
      assertEquals(afterFirst, nodes(board));
      assertTrue(board.reedit());
      assertEquals(afterSecond, nodes(board));
      assertFalse(board.canRedoEdit());
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void deletingTheWholeGameFromItsStartCanBeUndone() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit(GAME));
      Board board = Lizzie.board;
      int full = nodes(board);
      board.goToMoveNumber(0);
      board.deleteMoveNoHint();
      assertEquals(1, nodes(board));

      assertTrue(board.cleanedit(), "the deleted game can come back");
      assertEquals(full, nodes(board));
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void aClearedBoardGetsItsGameBack() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit(GAME));
      Board board = Lizzie.board;
      int full = nodes(board);
      board.goToMoveNumber(4);
      board.deleteMoveNoHint();
      board.clearByHand();
      assertEquals(1, nodes(board));
      board.clearByHand(); // nothing there: no step of its own

      assertTrue(board.cleanedit());
      assertEquals(full - 1, nodes(board));
      assertTrue(board.cleanedit(), "the edits before clearing are still there");
      assertEquals(full, nodes(board));
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void theQuestionBeforeDeletingLeavesTheBoardFreeForTheEngine() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      boolean[] locked = {true};
      boolean[] answer = {false};
      Board board =
          new Board() {
            @Override
            public void clearAfterMove() {}

            @Override
            boolean mayDeleteMoves() {
              locked[0] = Thread.holdsLock(this);
              return answer[0];
            }
          };
      Lizzie.board = board;
      assertTrue(SGFParser.loadFromStringforedit("(;SZ[5];B[aa];W[bb];B[cc])"));
      board.goToMoveNumber(2);
      board.deleteMove();
      assertFalse(locked[0], "engine threads wait for the board while the question is open");
      assertEquals(4, nodes(board));
      answer[0] = true;
      board.deleteMove();
      assertEquals(2, nodes(board));
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void insertingAMoveIsOneUndoStep() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit("(;SZ[5];B[aa];W[bb];B[cc];W[dd])"));
      Board board = Lizzie.board;
      board.goToMoveNumber(2);
      Lizzie.frame.insertMove(new int[] {4, 4}, true);
      assertEquals(6, nodes(board));

      assertTrue(board.cleanedit());
      assertEquals(5, nodes(board));
      assertFalse(board.canUndoEdit(), "one press undoes the insert");
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void aFileThatIsNoGameLeavesTheStoneSoundOn() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      Lizzie.config.playSound = true;
      assertFalse(SGFParser.loadFromString("not a game record"));
      assertTrue(Lizzie.config.playSound);
    }
  }

  @Test
  void undoWithNothingLeftLeavesTheGameAlone() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit(GAME));
      Board board = Lizzie.board;
      int full = nodes(board);
      board.goToMoveNumber(4);
      board.deleteMoveNoHint();
      assertTrue(board.cleanedit());

      assertFalse(board.cleanedit());
      assertFalse(board.cleanedit());

      assertEquals(full, nodes(board), "pressing Undo again must not wipe the game");
      assertTrue(board.canRedoEdit());
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void deleteBranchNeverTouchesTheMainLine() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit("(;SZ[5];B[aa](;W[bb];B[cc];W[dd])(;W[ab]))"));
      Board board = Lizzie.board;
      board.goToMoveNumber(3); // B[cc], after the fork at move 1

      board.deleteBranch();

      assertEquals(6, nodes(board), "the main line and the side branch both stay");
      assertEquals(4, board.getHistory().getStart().getDepth());

      BoardHistoryNode sideMove =
          board.getHistory().getStart().next().orElseThrow().getVariation(1).orElseThrow();
      board.moveToAnyPosition(sideMove);
      board.deleteBranch();

      assertEquals(5, nodes(board), "only the side branch W[ab] goes");
      assertEquals(4, board.getHistory().getStart().getDepth());
      awaitMoveListRefresh(board);
    }
  }

  /** The move-list refresh runs on its own thread; let it finish before the harness closes. */
  private static void awaitMoveListRefresh(Board board) throws InterruptedException {
    CountDownLatch done = new CountDownLatch(1);
    board.setMovelistAll(done::countDown);
    assertTrue(done.await(10, TimeUnit.SECONDS), "move-list refresh should finish");
  }
}
