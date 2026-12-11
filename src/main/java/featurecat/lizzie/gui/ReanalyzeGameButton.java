package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.AnalysisEngine;
import featurecat.lizzie.analysis.ReanalysisPlan;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.util.Utils;
import java.text.MessageFormat;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * The top-toolbar "Re-analyse" button: analyses the whole game again with the current komi and
 * rules. Moves whose analysis predates a komi or rule change are redone (see {@code
 * AnalysisEngine#shouldAnalyzeNode}), so the winrate graph is correct without stepping through the
 * game by hand.
 */
final class ReanalyzeGameButton {
  private ReanalyzeGameButton() {}

  static JFontButton create(ResourceBundle bundle, Runnable reanalyse) {
    JFontButton button = new JFontButton(bundle.getString("Menu.reanalyzeBtn"));
    button.setFocusable(false);
    button.setToolTipText(bundle.getString("Menu.reanalyzeTip"));
    button.setMargin(new java.awt.Insets(0, 0, 1, 0));
    button.addActionListener(e -> reanalyse.run());
    return button;
  }

  /** Re-analyse from the button, Ctrl+B or the lightning menu. */
  static void run(LizzieFrame frame) {
    if (frame == null) return;
    if (!SwingUtilities.isEventDispatchThread()) {
      SwingUtilities.invokeLater(() -> run(frame));
      return;
    }
    run(
        frame.isWholeGameAnalysisStartingOrRunning() ? null : frame.currentHistoryRoot(),
        () -> frame.flashAnalyzeGame(true, false),
        Utils::showMsg);
  }

  /**
   * Starts the analysis, or says that there is nothing to redo. Without this the request went out
   * empty and nothing at all happened, which looked like a broken button.
   */
  static void run(BoardHistoryNode root, Runnable reanalyse, Consumer<String> tell) {
    if (root != null && ReanalysisPlan.movesToRedo(root) == 0) {
      tell.accept(
          MessageFormat.format(
              Lizzie.resourceBundle.getString("Menu.reanalyzeNothing"),
              String.valueOf(AnalysisEngine.targetAnalysisVisits())));
      return;
    }
    reanalyse.run();
  }
}
