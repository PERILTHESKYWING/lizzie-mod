package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.gui.LizzieFrame;
import java.io.File;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Save writes to the file the game came from, also after an undo or after trying moves out. */
class GameKeepsItsFileTest {
  private final File previous = LizzieFrame.curFile;

  @AfterEach
  void restoreFile() {
    LizzieFrame.curFile = previous;
  }

  @Test
  void undoOfAnEditKeepsFileTitleAndKomi() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(19)) {
      File file = open();
      Board board = harness.board();
      board.getHistory().toStart();
      board.saveListForEdit();
      board.getHistory().place(5, 5, Stone.BLACK, true);

      assertTrue(board.cleanedit());

      assertSame(file, LizzieFrame.curFile);
      assertEquals("game.sgf", LizzieFrame.fileNameTitle);
      assertEquals(5.5, board.getHistory().getGameInfo().getKomi());
    }
  }

  @Test
  void puttingTheGameBackAfterTryingMovesKeepsFileTitleAndKomi() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(19)) {
      File file = open();
      String game = SGFParser.saveToString(false);
      harness.board().getHistory().place(5, 5, Stone.BLACK, true);

      assertTrue(SGFParser.putBack(game));

      assertSame(file, LizzieFrame.curFile);
      assertEquals("game.sgf", LizzieFrame.fileNameTitle);
      assertEquals(5.5, harness.board().getHistory().getGameInfo().getKomi());
    }
  }

  private static File open() {
    assertTrue(SGFParser.loadFromString("(;SZ[19]KM[7.5];B[aa];W[bb])"));
    Lizzie.config.readKomi = false; // komi stays as the player set it
    Lizzie.board.getHistory().getGameInfo().setKomi(5.5);
    LizzieFrame.fileNameTitle = "game.sgf";
    return LizzieFrame.curFile = new File("game.sgf");
  }
}
