package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.fox.FoxLiveSession;
import featurecat.lizzie.rules.Board;
import java.util.function.Consumer;

/**
 * Whether another mode owns the game record, so deleting and undoing must wait. An AI Coach game
 * keeps its own position: a stone it did not hear of leaves it waiting forever, so every way to
 * play, pass or change the record from the window comes through here.
 */
final class GameEditGuard {
  private GameEditGuard() {}

  /** True during Fox live or an AI Coach game; shows the reason. */
  static boolean blocked(LizzieFrame frame) {
    if (FoxLiveSession.rejectOrdinaryMutation()) return true;
    HumanSlGameController coachGame = coachGame(frame);
    if (coachGame == null) return false;
    coachGame.showDeleteBlockedHint();
    return true;
  }

  /** The AI Coach game in progress, or null. */
  static HumanSlGameController coachGame() {
    return coachGame(Lizzie.frame);
  }

  private static HumanSlGameController coachGame(LizzieFrame frame) {
    HumanSlGameController game = frame == null ? null : frame.humanSlGame;
    return game == null || game.isFinished() ? null : game;
  }

  /** True during an AI Coach game, which has to end before the action that asked; says so. */
  static boolean coachFirst() {
    HumanSlGameController coachGame = coachGame();
    if (coachGame == null) return false;
    coachGame.showGameFirstHint();
    return true;
  }

  /** As {@link #coachFirst()}, but a game that is over (its summary still shows) may be left. */
  static boolean coachPlaying() {
    HumanSlGameController coachGame = coachGame();
    return coachGame != null && !coachGame.isGameOver() && coachFirst();
  }

  /** True in an AI Coach game that hides the analysis until it is finished; says so. */
  static boolean analysisHidden() {
    HumanSlGameController coachGame = coachGame();
    if (coachGame == null || coachGame.isLiveAnalysisMode()) return false;
    if (coachGame.isGameOver()) coachGame.showGameFirstHint();
    else coachGame.showAnalysisHiddenHint();
    return true;
  }

  /** Plays a point for the side to move; in an AI Coach game it is the player's own move. */
  static void play(int[] point) {
    HumanSlGameController coachGame = coachGame();
    if (coachGame == null) Lizzie.board.place(point[0], point[1]);
    else coachGame.onBoardClicked(point[0], point[1]);
  }

  static void pass() {
    HumanSlGameController coachGame = coachGame();
    if (coachGame == null) Lizzie.board.pass();
    else coachGame.humanPass();
  }

  /** Clears, turns or recolours the whole record, unless an AI Coach game is played on it. */
  static void edit(Consumer<Board> change) {
    if (!coachFirst()) change.accept(Lizzie.board);
  }

  /** Deletes moves, unless an AI Coach game is played on them. */
  static void delete(Consumer<Board> deletion) {
    if (!blocked(Lizzie.frame)) deletion.accept(Lizzie.board);
  }
}
