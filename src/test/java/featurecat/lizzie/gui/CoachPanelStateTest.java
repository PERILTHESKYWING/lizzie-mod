package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.opponent.OpponentStyle;
import featurecat.lizzie.opponent.OpponentStyles;
import featurecat.lizzie.study.StudyRank;
import featurecat.lizzie.training.TrainingMode;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;

class CoachPanelStateTest {
  /** A game that was just started against {@code opponent}. */
  private static CoachGame game(OpponentStyle opponent) {
    return (CoachGame)
        Proxy.newProxyInstance(
            CoachGame.class.getClassLoader(),
            new Class<?>[] {CoachGame.class},
            (proxy, method, arguments) ->
                switch (method.getName()) {
                  case "opponentLabel" -> "Fox 9D";
                  case "opponent" -> opponent;
                  case "humanPlaysBlack", "isHumanTurn" -> true;
                  case "mode" -> TrainingMode.POST_GAME_REVIEW;
                  case "captures" -> new int[2];
                  case "humanWinrates" -> new double[0];
                  case "judgedMoves", "assist", "lastHumanMoveText", "result" -> null;
                  case "resultText" -> "";
                  case "humanElapsedMillis", "aiElapsedMillis" -> 0L;
                  case "gameKomi" -> 7.5;
                  default -> method.getReturnType() == boolean.class ? (Object) false : (Object) 0;
                });
  }

  private static CoachPanelState state(OpponentStyle opponent) {
    return CoachPanelState.of(game(opponent), (key, english) -> english);
  }

  @Test
  void aGhostIsCalledByItsNameAndNotByALevel() {
    Ghost ghost = new Ghost("Ko Yose", StudyRank.dan(9), false, null);
    CoachPanelState state = state(new GhostStyle(ghost));
    assertEquals("Ko Yose’s ghost", state.title().replace('\'', '’'));
    assertTrue(state.subtitle().contains("About as strong as 9d"), state.subtitle());
    assertEquals("Fox 9D AI", state(OpponentStyles.NATURAL).title());
  }
}
