package featurecat.lizzie.gui;

import featurecat.lizzie.fox.FoxLiveSession;

/** Whether another mode owns the game record, so deleting and undoing must wait. */
final class GameEditGuard {
  private GameEditGuard() {}

  /** True during Fox live or an AI Coach game; shows the reason. */
  static boolean blocked(LizzieFrame frame) {
    if (FoxLiveSession.rejectOrdinaryMutation()) return true;
    HumanSlGameController coachGame = frame.humanSlGame;
    if (coachGame == null || coachGame.isFinished()) return false;
    coachGame.showDeleteBlockedHint();
    return true;
  }
}
