package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.ContinueAnalysisPlan;
import featurecat.lizzie.analysis.WholeGameAnalysisPlan;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.util.Utils;
import javax.swing.SwingUtilities;

/**
 * Continue analysis (Alt+B, the toolbar and the Analysis menus): analyses only the moves that have
 * no result yet or a result made before the game changed, such as every move from an inserted move
 * onward, to the depth of the rest of the game, keeping the up-to-date results (the moves before
 * the change). It runs as the deep analysis does, in its window.
 */
final class ContinueAnalysisAction {
  private ContinueAnalysisAction() {}

  /** For the menus and the shortcut, which act on the main window. */
  static void runForApp() {
    run(Lizzie.frame);
  }

  static void run(LizzieFrame frame) {
    if (frame == null) return;
    if (!SwingUtilities.isEventDispatchThread()) {
      SwingUtilities.invokeLater(() -> run(frame));
      return;
    }
    if (frame.isWholeGameAnalysisStartingOrRunning()) {
      frame.openWholeGameDeepAnalysis(); // shows the analysis already running
      return;
    }
    BoardHistoryNode root = frame.currentHistoryRoot();
    if (root == null || WholeGameAnalysisPlan.countMainlineMoves(root) == 0) {
      Utils.showMsg(Lizzie.resourceBundle.getString("ContinueAnalysis.noGame"));
      return;
    }
    if (ContinueAnalysisPlan.of(root, 0).isEmpty()) {
      Utils.showMsgNoModalForTime(Lizzie.resourceBundle.getString("ContinueAnalysis.nothing"), 4);
      return;
    }
    frame.openWholeGameDeepAnalysis(
        dialog -> {
          // The dialog starts on the deep analysis depth chosen last: used when nothing has
          // been analysed yet.
          ContinueAnalysisPlan plan =
              ContinueAnalysisPlan.of(root, dialog.selectedOptions().deepVisits());
          dialog.startContinue(plan.positions().size(), plan.visits());
        });
  }
}
