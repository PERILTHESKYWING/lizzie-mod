package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.util.Utils;
import java.awt.GraphicsEnvironment;
import java.util.ResourceBundle;

/**
 * Undo delete and Redo delete (Edit menu, right-click menu, the toolbar's Undo button, Ctrl+Z and
 * Ctrl+Y): one edit back or forward per press, as many times as there are edits.
 */
public final class EditUndoAction {
  /** What the action needs from the window and the board. */
  interface Host {
    /** True when another mode owns the game (Fox live, an AI Coach game); it shows why. */
    boolean editingBlocked();

    /** Shows the game one edit back (or forward); false when no edit is left that way. */
    boolean step(boolean back);

    void showNothingLeft(boolean back);

    void refresh();
  }

  private final Host host;

  EditUndoAction(Host host) {
    this.host = host;
  }

  public static void undoForApp() {
    forApp().run(true);
  }

  public static void redoForApp() {
    forApp().run(false);
  }

  private static EditUndoAction forApp() {
    return new EditUndoAction(new AppHost(Lizzie.frame, Lizzie.board, Lizzie.resourceBundle));
  }

  /** Returns whether the game changed. */
  boolean run(boolean back) {
    if (host.editingBlocked()) return false;
    if (!host.step(back)) {
      host.showNothingLeft(back);
      return false;
    }
    host.refresh();
    return true;
  }

  private static final class AppHost implements Host {
    private final LizzieFrame frame;
    private final Board board;
    private final ResourceBundle strings;

    AppHost(LizzieFrame frame, Board board, ResourceBundle strings) {
      this.frame = frame;
      this.board = board;
      this.strings = strings;
    }

    @Override
    public boolean editingBlocked() {
      return GameEditGuard.blocked(frame);
    }

    @Override
    public boolean step(boolean back) {
      if (back ? !board.canUndoEdit() : !board.canRedoEdit()) return false;
      // game details (players, komi) stay as they are now; only the moves go back. A cleared board
      // has none, so there they come back with the game.
      GameInfo gameInfo = board.getHistory().getGameInfo();
      boolean cleared = board.getHistory().isEmptyBoard();
      boolean moved = back ? board.cleanedit() : board.reedit();
      if (moved && !cleared) board.getHistory().setGameInfo(gameInfo);
      return moved;
    }

    @Override
    public void showNothingLeft(boolean back) {
      if (GraphicsEnvironment.isHeadless()) return;
      String key = back ? "EditUndo.nothingToUndo" : "EditUndo.nothingToRedo";
      Utils.showMsgNoModalForTime(strings.getString(key), 2);
    }

    @Override
    public void refresh() {
      frame.redrawTree = true;
      frame.refresh();
    }
  }
}
