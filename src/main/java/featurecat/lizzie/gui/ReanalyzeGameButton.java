package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.ReanalysisPlan;
import featurecat.lizzie.analysis.WholeGameAnalysisPlan;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.ResourceBundle;
import java.util.function.Predicate;
import javax.swing.JOptionPane;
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
        question ->
            JOptionPane.showConfirmDialog(
                    frame,
                    wrapped(question),
                    Lizzie.resourceBundle.getString("Menu.reanalyzeBtn"),
                    JOptionPane.YES_NO_OPTION)
                == JOptionPane.YES_OPTION);
  }

  /**
   * Starts the analysis. When no move is stale or short of the lightning visits it would send
   * nothing, which looked like a broken button: it asks instead, and on yes marks the main line
   * stale so that every move is analysed again (after a network change, say).
   */
  static void run(BoardHistoryNode root, Runnable reanalyse, Predicate<String> analyseAnyway) {
    if (root != null
        && WholeGameAnalysisPlan.countMainlineMoves(root) > 0
        && ReanalysisPlan.movesToRedo(root) == 0) {
      if (!analyseAnyway.test(Lizzie.resourceBundle.getString("Menu.reanalyzeNothing"))) return;
      ReanalysisPlan.markAllToRedo(root);
    }
    reanalyse.run();
  }

  /** The question as a block a few hundred pixels wide instead of one line across the screen. */
  static String wrapped(String text) {
    String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    return "<html><div style='width:360px'>" + escaped + "</div></html>";
  }
}
