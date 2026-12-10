package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.SideBranches;
import featurecat.lizzie.util.Utils;
import java.text.MessageFormat;
import java.util.ResourceBundle;
import javax.swing.JOptionPane;

/**
 * Edit → Delete all branches except main line (Ctrl+Delete): asks once, then keeps only the game's
 * main line. Undo delete brings the branches back.
 */
public final class DeleteSideBranchesAction {
  /** What the action needs from the window and the board. */
  interface Host {
    /** True when another mode owns the game (Fox live, an AI Coach game); it shows why. */
    boolean editingBlocked();

    BoardHistoryNode gameRoot();

    void showNothingToDelete();

    boolean confirm(SideBranches.Count count);

    /** Deletes the branches; false when the board could not leave the branch it shows. */
    boolean keepMainLine();

    void refresh();
  }

  enum Outcome {
    BLOCKED,
    NOTHING_TO_DELETE,
    CANCELED,
    NOT_DELETED,
    DELETED
  }

  private final Host host;

  DeleteSideBranchesAction(Host host) {
    this.host = host;
  }

  /** Runs the action on the app's board, with dialogs over its main window. */
  public static void runForApp() {
    new DeleteSideBranchesAction(new AppHost(Lizzie.frame, Lizzie.board, Lizzie.resourceBundle))
        .run();
  }

  /**
   * Edit → Delete branch (Shift+Delete): deletes the side branch shown. On the main line there is
   * no side branch to delete, so it only says so.
   */
  public static void deleteBranchForApp() {
    LizzieFrame frame = Lizzie.frame;
    Board board = Lizzie.board;
    if (GameEditGuard.blocked(frame)) return;
    if (board.getHistory().getCurrentHistoryNode().isMainTrunk()) {
      String text = Lizzie.resourceBundle.getString("Menu.deleteBranch.mainLine");
      Utils.showMsgNoModalForTime(text, 4);
      return;
    }
    board.deleteBranch();
    frame.refresh();
  }

  Outcome run() {
    if (host.editingBlocked()) return Outcome.BLOCKED;
    SideBranches.Count count = SideBranches.count(host.gameRoot());
    if (count.isEmpty()) {
      host.showNothingToDelete();
      return Outcome.NOTHING_TO_DELETE;
    }
    if (!host.confirm(count)) return Outcome.CANCELED;
    boolean deleted = host.keepMainLine();
    host.refresh();
    return deleted ? Outcome.DELETED : Outcome.NOT_DELETED;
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
    public BoardHistoryNode gameRoot() {
      return board.getHistory().getStart();
    }

    @Override
    public void showNothingToDelete() {
      Utils.showMsgNoModalForTime(strings.getString("Menu.deleteSideBranches.none"), 3);
    }

    @Override
    public boolean confirm(SideBranches.Count count) {
      String message =
          MessageFormat.format(
              strings.getString("Menu.deleteSideBranches.confirm"),
              count.branches(),
              count.moves());
      return JOptionPane.showConfirmDialog(
              frame, message, strings.getString("LizzieFrame.delete"), JOptionPane.OK_CANCEL_OPTION)
          == JOptionPane.OK_OPTION;
    }

    @Override
    public boolean keepMainLine() {
      return SideBranches.keepMainLine(board);
    }

    @Override
    public void refresh() {
      frame.redrawTree = true;
      frame.refresh();
    }
  }
}
