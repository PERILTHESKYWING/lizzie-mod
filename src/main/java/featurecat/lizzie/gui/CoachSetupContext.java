package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.analysis.RulePreset;
import featurecat.lizzie.rules.BoardHistoryList;

/**
 * What the AI Coach setup takes from the main window: whether its board has a position to start
 * from, the komi of an even game under its current rules, and whether Clawd shows in the panel.
 */
record CoachSetupContext(boolean fromCurrentAvailable, double evenKomi, ClawdSetting clawd) {
  CoachSetupContext(boolean fromCurrentAvailable, double evenKomi) {
    this(fromCurrentAvailable, evenKomi, new ClawdSetting(() -> null));
  }

  static CoachSetupContext ofMainWindow() {
    BoardHistoryList history = Lizzie.board.getHistory();
    GameInfo game = history.getGameInfo();
    Config config = Lizzie.config;
    return new CoachSetupContext(
        history.getMoveNumber() > 0,
        RulePreset.evenGameKomi(config, game.getKomi(), game.getHandicap() > 0),
        new ClawdSetting(() -> config));
  }
}
