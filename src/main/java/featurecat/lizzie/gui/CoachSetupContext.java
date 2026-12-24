package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.analysis.RulePreset;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.HandicapPoints;

/**
 * What the AI Coach setup takes from the main window: whether its board has a position to start
 * from, the komi of an even game under its current rules, the most handicap stones its size takes,
 * and whether Clawd shows in the panel.
 */
record CoachSetupContext(
    boolean fromCurrentAvailable, double evenKomi, int maxHandicap, ClawdSetting clawd) {
  CoachSetupContext(boolean fromCurrentAvailable, double evenKomi) {
    this(fromCurrentAvailable, evenKomi, 9, new ClawdSetting(() -> null));
  }

  static CoachSetupContext ofMainWindow() {
    BoardHistoryList history = Lizzie.board.getHistory();
    GameInfo game = history.getGameInfo();
    Config config = Lizzie.config;
    return new CoachSetupContext(
        history.getMoveNumber() > 0,
        RulePreset.evenGameKomi(config, game.getKomi(), game.getHandicap() > 0),
        HandicapPoints.most(Board.boardWidth, Board.boardHeight),
        new ClawdSetting(() -> config));
  }
}
