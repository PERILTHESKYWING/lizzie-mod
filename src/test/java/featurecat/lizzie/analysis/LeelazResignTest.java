package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.gui.GtpConsolePane;
import featurecat.lizzie.gui.LizzieFrame;
import featurecat.lizzie.gui.Menu;
import featurecat.lizzie.gui.Message;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ResourceBundle;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** When the engine resigns a game against the player, the game is over and the board free again. */
class LeelazResignTest {
  @TempDir Path tmp;

  static class GameFrame extends LizzieFrame {
    int stopped;

    @Override
    public boolean stopAiPlayingAndPolicy() {
      stopped++;
      return true;
    }

    @Override
    public void setResult(String result) {}

    @Override
    public void refresh() {}
  }

  static class GameBoard extends Board {
    BoardHistoryList game;

    @Override
    public BoardHistoryList getHistory() {
      return game;
    }
  }

  static class EngineMenu extends Menu {
    String shown;

    @Override
    public void toggleEngineMenuStatus(boolean isPondering, boolean isThinking) {
      shown = isThinking ? "thinking" : isPondering ? "analysing" : "ready";
    }
  }

  static class ShownMessage extends Message {
    @Override
    public boolean isVisible() {
      return true;
    }
  }

  static class HiddenConsole extends GtpConsolePane {
    HiddenConsole() {
      super(null);
    }

    @Override
    public boolean isVisible() {
      return false;
    }
  }

  static class QuietEngine extends Leelaz {
    int ponderToggles;

    QuietEngine() throws IOException {
      super("");
    }

    @Override
    public void sendCommand(String command) {}

    @Override
    public void togglePonder() {
      ponderToggles++;
    }
  }

  private LizzieFrame oldFrame;
  private Config oldConfig;
  private Board oldBoard;
  private ResourceBundle oldBundle;
  private Leelaz oldEngine;
  private GtpConsolePane oldConsole;
  private Menu oldMenu;
  private EngineMenu menu;
  private GameFrame frame;
  private GameBoard board;
  private QuietEngine engine;

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    f.setAccessible(true);
    return (T) ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
  }

  @BeforeEach
  void startGame() throws Exception {
    oldFrame = Lizzie.frame;
    oldConfig = Lizzie.config;
    oldBoard = Lizzie.board;
    oldBundle = Lizzie.resourceBundle;
    oldEngine = Lizzie.leelaz;
    oldConsole = Lizzie.gtpConsole;
    oldMenu = LizzieFrame.menu;
    menu = allocate(EngineMenu.class);
    LizzieFrame.menu = menu;
    Lizzie.gtpConsole = allocate(HiddenConsole.class);
    Lizzie.config = ConfigTestHelper.createForTests(tmp);
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings");
    frame = allocate(GameFrame.class);
    frame.isPlayingAgainstLeelaz = true;
    frame.playerIsBlack = true;
    Lizzie.frame = frame;
    board = allocate(GameBoard.class);
    board.game = new BoardHistoryList(BoardData.empty(Board.boardWidth, Board.boardHeight));
    Lizzie.board = board;
    engine = new QuietEngine();
    engine.msg = allocate(ShownMessage.class);
    engine.isThinking = true;
    Lizzie.leelaz = engine;
  }

  @AfterEach
  void restore() {
    Lizzie.frame = oldFrame;
    Lizzie.config = oldConfig;
    Lizzie.board = oldBoard;
    Lizzie.resourceBundle = oldBundle;
    Lizzie.leelaz = oldEngine;
    Lizzie.gtpConsole = oldConsole;
    LizzieFrame.menu = oldMenu;
  }

  private void engineSays(String line) throws Exception {
    Method parse = Leelaz.class.getDeclaredMethod("parseLine", String.class);
    parse.setAccessible(true);
    parse.invoke(engine, line);
    SwingUtilities.invokeAndWait(() -> {});
  }

  @Test
  void theGameEndsWithItsResult() throws Exception {
    engineSays("play resign");
    assertEquals(
        Lizzie.resourceBundle.getString("Leelaz.blackWin"), board.game.getGameInfo().getResult());
    assertEquals(1, frame.stopped);
    assertEquals("ready", menu.shown);
    assertEquals(0, engine.ponderToggles);
  }

  @Test
  void aGameOnAnotherBoardGoesOnAsBefore() throws Exception {
    frame.bothSync = true;
    engineSays("play resign");
    assertEquals(0, frame.stopped);
    assertEquals(1, engine.ponderToggles);
  }
}
