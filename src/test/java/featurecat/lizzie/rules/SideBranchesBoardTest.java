package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class SideBranchesBoardTest {
  private static final int SIZE = 5;
  private static final String GAME = "(;SZ[5];B[aa](;W[bb];B[cc](;W[dd])(;W[ee]))(;W[ab];B[ac]))";

  @Test
  void deletesTheBranchesShownAndUndoBringsThemAndThePositionBack() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      assertTrue(SGFParser.loadFromStringforedit(GAME));
      Board board = Lizzie.board;
      BoardHistoryNode root = board.getHistory().getStart();
      BoardHistoryNode b1 = root.next().orElseThrow();
      BoardHistoryNode branchEnd = b1.getVariation(1).orElseThrow().next().orElseThrow();
      board.moveToAnyPosition(branchEnd);
      assertEquals(2, SideBranches.count(root).branches());

      assertTrue(SideBranches.keepMainLine(board));

      assertSame(b1, harness.current(), "the board leaves the branch for its main-line move");
      assertTrue(SideBranches.count(board.getHistory().getStart()).isEmpty());
      assertEquals(4, board.getHistory().getStart().getDepth());
      String saved = SGFParser.saveToString(false);
      assertFalse(saved.contains("W[ab]"), saved);
      assertFalse(saved.contains("W[ee]"), saved);
      assertTrue(saved.contains("W[dd]"), saved);

      board.cleanedit();
      BoardHistoryNode restored = harness.current();
      assertTrue(RulesLayerTestHarness.sameLastMove(restored.getData(), 0, 2));
      assertEquals(2, SideBranches.count(board.getHistory().getStart()).branches());

      board.reedit();
      assertTrue(SideBranches.count(board.getHistory().getStart()).isEmpty());
      assertTrue(harness.current().isMainTrunk());
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void aPositionOnTheMainLineStaysWhereItIs() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      assertTrue(SGFParser.loadFromStringforedit(GAME));
      Board board = Lizzie.board;
      board.nextMove(false);
      board.nextMove(false);
      board.nextMove(false);
      BoardHistoryNode shown = harness.current();
      assertTrue(RulesLayerTestHarness.sameLastMove(shown.getData(), 2, 2));

      assertTrue(SideBranches.keepMainLine(board));

      assertSame(shown, harness.current());
      Optional<BoardHistoryNode> next = shown.next();
      assertTrue(next.isPresent());
      assertEquals(1, shown.numberOfChildren());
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
