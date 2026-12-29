package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.boss.FakeKataGo.Says;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.PlayerHabits;
import featurecat.lizzie.study.AnswerLog.Answer;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class MirrorTest {
  private static final int LEVEL = 21;

  private static int point(String name) {
    return StudyQuery.point(name, 19, 19);
  }

  /** Somebody who opened all of their games at the 5-4 point. */
  private static Ghost ghost() {
    PlayerHabits habits = new PlayerHabits();
    GameMetadata info =
        new GameMetadata("me", "", "", "", "", "", "", "", "", 19, 19, "", 7.5, 0, "");
    int[] moves = {point("P16"), point("D4")};
    for (int i = 0; i < 12; i++) {
      PlayedGame game =
          new PlayedGame("g" + i, info, new GoPosition(19, 19), moves, new boolean[] {true, false});
      habits.add(game, true);
    }
    return new Ghost("", new StudyRank(LEVEL), false, habits);
  }

  @Test
  void theOddsLeanToWhatThePlayerDoes() {
    double[] human = new double[362];
    java.util.Arrays.fill(human, 1.0 / 400);
    human[point("K10")] = -1;
    double[] odds = new Mirror(ghost()).odds(new GoPosition(19, 19), human);
    // Every corner looks the same on the empty board.
    int best = 0;
    for (int p = 0; p < 361; p++) if (odds[p] > odds[best]) best = p;
    assertTrue(odds[best] > 0.05, "" + odds[best]);
    assertTrue(odds[point("P16")] > 10 * human[point("P16")]);
    assertEquals(-1, odds[point("K10")], 1e-9);
    assertEquals(1.0 / 400, human[point("P16")], 1e-12, "what was given stays as it is");
  }

  @Test
  void theReflectionPlaysThePlayersOwnOpening() throws Exception {
    FakeKataGo kataGo = new FakeKataGo(q -> new Says(0, 0, List.of("Q16"), List.of(0.0)));
    Answer once =
        new Answer(Instant.EPOCH, Fight.KIND, "", "mirror", "", true, 21, 0, "", 0, "m", 0);
    Challenge challenge = Mirror.challenge(LEVEL, List.of(once));
    assertFalse(challenge.black(), "colours take turns");
    assertTrue(Mirror.challenge(LEVEL, List.of()).black());
    Manner onlyCorners =
        (position, human) -> {
          double[] few = new double[human.length];
          for (String name : List.of("P16", "K10")) few[point(name)] = 0.5;
          return new Mirror(ghost()).odds(position, few);
        };
    BoardFight fight =
        new BoardFight(challenge, onlyCorners, kataGo.engine, kataGo::hands, () -> 0.5, 10);
    fight.start();
    kataGo.until(() -> fight.state() == Fight.State.YOURS);
    assertEquals("P16", StudyQuery.name(fight.last(), 19, 19));
  }
}
