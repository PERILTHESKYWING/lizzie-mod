package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.gui.BottomToolbar;
import featurecat.lizzie.gui.LizzieFrame;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JButton;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Undoing an edit and coming back from trying moves show the same game, not a new one. */
class SameGameRebuiltTest {
  private static final File FILE = new File("game.sgf");

  private RulesLayerTestHarness env;
  private Board board;
  private File fileBefore;
  private String titleBefore;
  private BottomToolbar toolbarBefore;

  @BeforeEach
  void open() throws Exception {
    fileBefore = LizzieFrame.curFile;
    titleBefore = LizzieFrame.fileNameTitle;
    env = RulesLayerTestHarness.open(9);
    Lizzie.leelaz = null;
    toolbarBefore = LizzieFrame.toolbar;
    LizzieFrame.toolbar = RulesLayerTestHarness.allocate(BottomToolbar.class);
    Field button = BottomToolbar.class.getDeclaredField("tryPlay");
    button.setAccessible(true);
    button.set(LizzieFrame.toolbar, new JButton());
    board = env.board();
    assertTrue(SGFParser.loadFromString("(;SZ[9];B[aa];W[bb](;B[cc];W[dd];B[ee])(;B[ff];W[gg]))"));
    LizzieFrame.curFile = FILE;
    LizzieFrame.fileNameTitle = "game.sgf";
  }

  @AfterEach
  void close() throws Exception {
    CountDownLatch done = new CountDownLatch(1);
    board.setMovelistAll(done::countDown);
    assertTrue(done.await(10, TimeUnit.SECONDS));
    env.close();
    LizzieFrame.toolbar = toolbarBefore;
    LizzieFrame.curFile = fileBefore;
    LizzieFrame.fileNameTitle = titleBefore;
  }

  @Test
  void anUndoneEditLeavesTheGameInItsFile() {
    board.goToMoveNumber(5);
    board.deleteMoveNoHint();

    assertTrue(board.cleanedit());

    assertSame(FILE, LizzieFrame.curFile, "Save goes on writing the opened file");
    assertEquals("game.sgf", LizzieFrame.fileNameTitle);
    board.clear(false);
    assertSame(null, LizzieFrame.curFile, "a new game has no file yet");
  }

  @Test
  void triedMovesGoAwayAndEverythingElseComesBack() throws Exception {
    board.goToMoveNumber(5);
    board.deleteMoveNoHint();
    board.goToMoveNumber(2);
    String game = moves();

    Lizzie.frame.tryPlay(false);

    assertTrue(Lizzie.frame.isTrying);
    assertEquals(
        0, board.getHistory().getCurrentHistoryNode().numberOfChildren(), "no line is left");
    assertFalse(board.canUndoEdit(), "the edits before belong to the real game");
    board.place(4, 4, Stone.BLACK);
    board.place(5, 4, Stone.WHITE);
    board.deleteMoveNoHint();
    assertTrue(board.cleanedit());
    assertTrue(Lizzie.frame.isTrying, "undoing an edit of the trial does not end it");
    assertTrue(board.getData().stones[Board.getIndex(5, 4)].isWhite());

    Lizzie.frame.tryPlay(false);

    assertFalse(Lizzie.frame.isTrying);
    assertEquals(game, moves());
    assertEquals(2, board.getData().moveNumber);
    assertSame(FILE, LizzieFrame.curFile);
    assertTrue(board.canUndoEdit());
    assertTrue(board.cleanedit());
    board.goToMoveNumber(5);
    assertEquals(5, board.getData().moveNumber, "the edit before the trial can be undone");
  }

  @Test
  void theAutomaticSaveKeepsTheRealGameWhileMovesAreTried(@TempDir Path folder) throws Exception {
    Lizzie.config.saveBoardConfig = new JSONObject();
    Lizzie.config.saveBoard = new JSONObject();
    setConfig("saveBoardFilename", folder.resolve("save.json").toString());
    setConfig("runtimeWorkDirectoryOverride", folder.toFile());
    board.goToMoveNumber(2);
    Lizzie.frame.tryPlay(false);
    board.place(4, 4, Stone.BLACK);

    Lizzie.frame.saveAutoGame(1);

    String saved = Files.readString(folder.resolve("save/autoGame1.sgf"));
    assertTrue(saved.contains("B[ee])(;B[ff];W[gg])"), saved);
    assertTrue(saved.contains(";B[cc];W[dd]"), saved);
    Lizzie.frame.tryPlay(false);
  }

  private static void setConfig(String name, Object value) throws Exception {
    Field field = Config.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(Lizzie.config, value);
  }

  private static String moves() throws Exception {
    String sgf = SGFParser.saveToString(false);
    return sgf.substring(sgf.indexOf(";B[aa]"));
  }
}
