package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.DefaultRules;
import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.opponent.OpponentStyle;
import featurecat.lizzie.opponent.OpponentStyles;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.HandicapPoints;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.training.CoachLevel;
import java.awt.Window;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What the AI Coach setup takes from the main window: whether its board has a position to start
 * from, the komi of a new even game and of the game on it, the most handicap stones its size takes,
 * whether Clawd shows in the panel, and the playing styles to choose from. With {@code ghostWanted}
 * the sheet opens on the last style, a ghost, at that strength.
 */
record CoachSetupContext(
    boolean fromCurrentAvailable,
    double evenKomi,
    double currentKomi,
    int maxHandicap,
    ClawdSetting clawd,
    List<OpponentStyle> styles,
    CoachLevel ghostWanted) {
  CoachSetupContext(boolean fromCurrentAvailable, double evenKomi) {
    this(fromCurrentAvailable, evenKomi, 9, new ClawdSetting(() -> null));
  }

  CoachSetupContext(
      boolean fromCurrentAvailable, double evenKomi, int maxHandicap, ClawdSetting clawd) {
    this(fromCurrentAvailable, evenKomi, maxHandicap, clawd, OpponentStyles.ALL, null);
  }

  CoachSetupContext(
      boolean fromCurrentAvailable,
      double evenKomi,
      int maxHandicap,
      ClawdSetting clawd,
      List<OpponentStyle> styles,
      CoachLevel ghostWanted) {
    this(fromCurrentAvailable, evenKomi, evenKomi, maxHandicap, clawd, styles, ghostWanted);
  }

  /** For a sheet opened from {@code owner}: the main window also offers the ghost it has read. */
  static CoachSetupContext ofWindow(Window owner) {
    GhostHome ghosts = owner instanceof LizzieFrame frame ? frame.study.ghosts() : null;
    GhostStyle ghost = ghosts == null ? null : ghosts.style();
    boolean wanted = ghost != null && ghosts.takeWish();
    BoardHistoryList history = Lizzie.board.getHistory();
    GameInfo game = history.getGameInfo();
    Config config = Lizzie.config;
    return new CoachSetupContext(
        hasPosition(history),
        DefaultRules.nextEvenGameKomi(
            config, game.getKomi(), game.getHandicap() > 0, !EmptyBoardHint.isEmptyGame(history)),
        game.getKomi(),
        HandicapPoints.most(Board.boardWidth, Board.boardHeight),
        new ClawdSetting(() -> config),
        withGhost(ghost),
        wanted ? GhostHome.level(ghost.ghost()) : null);
  }

  /** Moves, or stones that were set up: a problem or a handicap game can be played from too. */
  static boolean hasPosition(BoardHistoryList history) {
    return history.getMoveNumber() > 0
        || Arrays.stream(history.getStones()).anyMatch(stone -> stone != Stone.EMPTY);
  }

  static List<OpponentStyle> withGhost(OpponentStyle ghost) {
    if (ghost == null) return OpponentStyles.ALL;
    List<OpponentStyle> styles = new ArrayList<>(OpponentStyles.ALL);
    styles.add(ghost);
    return List.copyOf(styles);
  }
}
