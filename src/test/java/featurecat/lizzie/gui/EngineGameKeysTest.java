package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.gui.EngineGameTakeBack.Result;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import javax.swing.JPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** In a game against the engine no key leaves the position or plays in the engine's place. */
class EngineGameKeysTest {
  @TempDir Path tmp;

  static class QuietFrame extends LizzieFrame {
    @Override
    public void refresh() {}
  }

  /** Keeps a real game and writes down everything that would change what is shown. */
  static class RecordingBoard extends Board {
    BoardHistoryList game;
    List<String> calls;

    @Override
    public BoardHistoryList getHistory() {
      return game;
    }

    @Override
    public BoardData getData() {
      return game.getData();
    }

    @Override
    public boolean previousMove(boolean refresh) {
      calls.add("back");
      return game.previous().isPresent();
    }

    @Override
    public boolean nextMove(boolean refresh) {
      calls.add("forward");
      return game.next().isPresent();
    }

    @Override
    public boolean undoToChildOfPreviousWithVariation() {
      calls.add("junction");
      return false;
    }

    @Override
    public void clearByHand() {
      calls.add("clear");
    }

    @Override
    public void deleteMove() {
      calls.add("delete");
    }

    @Override
    public void SpinAndMirror(int type) {
      calls.add("turn");
    }

    @Override
    public void exchangeBlackWhite() {
      calls.add("swap colours");
    }

    @Override
    public void moveBranchDown() {
      calls.add("branch down");
    }

    @Override
    public boolean canUndoEdit() {
      return true;
    }

    @Override
    public boolean cleanedit() {
      calls.add("undo");
      return true;
    }

    @Override
    public void pass() {
      calls.add("pass");
    }

    @Override
    public void place(int x, int y) {
      calls.add("place");
    }

    @Override
    public void clearAfterMove() {}
  }

  private LizzieFrame oldFrame;
  private Config oldConfig;
  private Board oldBoard;
  private ResourceBundle oldBundle;
  private Leelaz oldEngine;
  private QuietFrame frame;
  private RecordingBoard board;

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
    Lizzie.config = ConfigTestHelper.createForTests(tmp);
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings");
    Lizzie.leelaz = null;
    frame = allocate(QuietFrame.class);
    frame.isPlayingAgainstLeelaz = true;
    frame.playerIsBlack = true;
    Lizzie.frame = frame;
    board = allocate(RecordingBoard.class);
    board.calls = new ArrayList<>();
    board.game = new BoardHistoryList(BoardData.empty(Board.boardWidth, Board.boardHeight));
    Lizzie.board = board;
  }

  @AfterEach
  void restore() {
    Lizzie.frame = oldFrame;
    Lizzie.config = oldConfig;
    Lizzie.board = oldBoard;
    Lizzie.resourceBundle = oldBundle;
    Lizzie.leelaz = oldEngine;
  }

  private void moves(int count) {
    for (int i = 0; i < count; i++) {
      board.game.place(
          board.game.getMoveNumber(), 3, board.game.isBlacksTurn() ? Stone.BLACK : Stone.WHITE);
    }
  }

  private void press(int code, int modifiers) {
    KeyEvent key =
        new KeyEvent(
            new JPanel(), KeyEvent.KEY_PRESSED, 1, modifiers, code, KeyEvent.CHAR_UNDEFINED);
    new Input().keyPressed(key);
    new InputIndependentMainBoard().keyPressed(key);
  }

  @Test
  void keysThatLeaveOrChangeTheGameDoNothing() {
    moves(4);
    int ctrl = InputEvent.CTRL_DOWN_MASK, shift = InputEvent.SHIFT_DOWN_MASK;
    press(KeyEvent.VK_HOME, 0);
    press(KeyEvent.VK_END, 0);
    press(KeyEvent.VK_UP, shift);
    press(KeyEvent.VK_LEFT, ctrl);
    press(KeyEvent.VK_B, 0);
    press(KeyEvent.VK_HOME, ctrl);
    press(KeyEvent.VK_DELETE, 0);
    press(KeyEvent.VK_Z, ctrl);
    press(KeyEvent.VK_LEFT, ctrl | InputEvent.ALT_DOWN_MASK);
    assertEquals(List.of(), board.calls);

    frame.isPlayingAgainstLeelaz = false;
    press(KeyEvent.VK_HOME, ctrl);
    press(KeyEvent.VK_DELETE, 0);
    assertEquals(List.of("clear", "clear", "delete", "delete"), board.calls);
  }

  @Test
  void onceBothHavePassedTheGameCanBeLookedThrough() {
    moves(3);
    board.game.pass(Stone.WHITE);
    press(KeyEvent.VK_HOME, 0);
    assertEquals(List.of(), board.calls);

    board.game.pass(Stone.BLACK);
    press(KeyEvent.VK_HOME, 0);
    assertEquals(0, board.game.getMoveNumber());
    press(KeyEvent.VK_END, 0);
    assertEquals(5, board.game.getMoveNumber());

    // The game itself is still on: its record stays, and taking back the passes goes on with it.
    board.calls.clear();
    press(KeyEvent.VK_DELETE, 0);
    assertEquals(List.of(), board.calls);
    frame.undoForRightClick();
    assertEquals(4, board.game.getMoveNumber());
  }

  @Test
  void onlyThePlayerPassesAndPlaysOnTheirTurn() {
    moves(3); // White, the engine, is to move
    press(KeyEvent.VK_P, 0);
    GameEditGuard.play(new int[] {10, 10});
    assertEquals(List.of(), board.calls);
    moves(1);
    press(KeyEvent.VK_P, 0);
    GameEditGuard.play(new int[] {10, 10});
    assertEquals(List.of("pass", "pass", "place"), board.calls);
  }

  @Test
  void takingBackEndsOnThePlayersTurn() {
    moves(4);
    BoardHistoryNode end = board.game.getCurrentHistoryNode();
    frame.undoForRightClick();
    assertSame(end.previous().get().previous().get(), board.game.getCurrentHistoryNode());

    // The engine's turn without a search (it failed or was stopped): only the player's own move.
    board.game.next();
    frame.undoForRightClick();
    assertSame(end.previous().get().previous().get(), board.game.getCurrentHistoryNode());

    frame.undoForRightClick();
    assertEquals(0, board.game.getMoveNumber());
    frame.undoForRightClick();
    assertEquals(0, board.game.getMoveNumber());
  }

  @Test
  void nothingIsTakenBackBeforeThePlayersFirstMoveOrWhileTheEngineThinks() {
    moves(1); // Black is the engine now
    BoardHistoryNode first = board.game.getCurrentHistoryNode();
    EngineGameTakeBack.Steps steps =
        new EngineGameTakeBack.Steps() {
          @Override
          public BoardHistoryNode shown() {
            return board.game.getCurrentHistoryNode();
          }

          @Override
          public boolean back() {
            return board.previousMove(true);
          }
        };
    assertEquals(Result.NOTHING, EngineGameTakeBack.run(steps, false, false));
    assertEquals(Result.ENGINE_THINKS, EngineGameTakeBack.run(steps, true, true));
    assertSame(first, board.game.getCurrentHistoryNode());
    assertEquals(Result.DONE, EngineGameTakeBack.run(steps, true, false));
    assertEquals(0, board.game.getMoveNumber());
  }

  @Test
  void stonesArePickedUpOnlyWhereTheyCanBePutDownAgain() {
    Lizzie.config.allowDrag = true;
    assertEquals(false, GameEditGuard.stonesMove(frame));
    frame.isPlayingAgainstLeelaz = false;
    assertEquals(true, GameEditGuard.stonesMove(frame));
    frame.isAnaPlayingAgainstLeelaz = true;
    assertEquals(false, GameEditGuard.stonesMove(frame));
    frame.isAnaPlayingAgainstLeelaz = false;
    frame.isTrying = true;
    assertEquals(false, GameEditGuard.stonesMove(frame));
  }

  @Test
  void noOtherGameTakesTheBoardWhileOneIsPlayed() throws Exception {
    moves(2);
    BoardHistoryNode shown = board.game.getCurrentHistoryNode();
    List<Boolean> told = new ArrayList<>();
    String sgf = "(;SZ[19];B[aa];W[bb];B[cc])";
    javax.swing.SwingUtilities.invokeAndWait(
        () -> frame.loadDownloadedSgfString(sgf, 0, true, true, null, told::add));
    assertEquals(List.of(false), told);
    assertSame(shown, board.game.getCurrentHistoryNode());
  }

  @Test
  void swappingTheColoursLeavesTheOrderOfTheVariationsAlone() {
    frame.isPlayingAgainstLeelaz = false;
    int shift = InputEvent.SHIFT_DOWN_MASK;
    press(KeyEvent.VK_RIGHT, shift | InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK);
    assertEquals(List.of("swap colours", "swap colours"), board.calls);
    press(KeyEvent.VK_RIGHT, shift);
    assertEquals(4, board.calls.size());
  }
}
