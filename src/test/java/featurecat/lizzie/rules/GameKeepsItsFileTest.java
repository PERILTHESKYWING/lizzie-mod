package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.gui.LizzieFrame;
import featurecat.lizzie.gui.SgfSaveCoordinator;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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

  @Test
  void aPlayedGameIsWrittenAsItWasUnderANameWindowsAllows(@TempDir Path folder) throws Exception {
    String startedFrom = System.setProperty("user.dir", folder.toString());
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(19)) {
      open();
      GameInfo info = harness.board().getHistory().getGameInfo();
      info.setPlayerBlack("a/b: \"x\"");
      info.setPlayerWhite("who?");

      Thread writer = Lizzie.frame.autoSavePlayedGame();
      harness.board().getHistory().place(5, 5, Stone.BLACK, true); // the board is used again
      writer.join();

      try (Stream<Path> files = Files.list(folder.resolve("MyGames"))) {
        Path game = files.findFirst().orElseThrow();
        assertTrue(
            game.getFileName().toString().endsWith("(a.b. 'x'_Vs_who.).sgf"), game.toString());
        assertTrue(Files.readString(game).contains(";W[bb]"));
        assertFalse(Files.readString(game).contains(";B[ff]"));
      }
    } finally {
      System.setProperty("user.dir", startedFrom);
    }
  }

  @Test
  void theTitleNamesTheFileTheGameWasSavedTo(@TempDir Path folder) throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(19)) {
      open();
      Lizzie.config.persisted = new JSONObject().put("filesystem", new JSONObject());
      Lizzie.config.showReplaceFileHint = false;
      File saved = LizzieFrame.curFile = folder.resolve("saved.sgf").toFile();

      SwingUtilities.invokeAndWait(Lizzie.frame::saveOriFile);
      SgfSaveCoordinator.pendingSaves().get(10, TimeUnit.SECONDS);

      assertTrue(Files.readString(saved.toPath()).contains(";W[bb]"));
      assertEquals("saved.sgf", LizzieFrame.fileNameTitle);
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
