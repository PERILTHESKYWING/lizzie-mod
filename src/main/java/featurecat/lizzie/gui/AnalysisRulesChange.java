package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.analysis.AnalysisRulesSignature;
import featurecat.lizzie.rules.Board;

/**
 * A change to the analysis rule settings. When it changes the rules analysis runs with, the results
 * the game already has belong to other rules: they are marked stale, so Continue analysis redoes
 * them and they are not stored as results of the new rules.
 */
final class AnalysisRulesChange {
  private AnalysisRulesChange() {}

  static void apply(Config config, Board board, Runnable change) {
    String before = AnalysisRulesSignature.of(config);
    change.run();
    if (board != null && !before.equals(AnalysisRulesSignature.of(config))) {
      board.clearBestMovesAfter(board.getHistory().getStart());
    }
  }
}
