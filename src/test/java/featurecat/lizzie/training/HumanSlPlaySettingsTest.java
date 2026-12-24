package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import featurecat.lizzie.opponent.OpponentStyles;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HumanSlPlaySettingsTest {
  @Test
  void aHandicapMakesThePlayerARankWeakerForEachStone() {
    assertEquals("rank_1d_3d", CoachLevel.DAN_3.play().givingHandicap(2).profile());
    assertEquals("rank_1k_3d", CoachLevel.DAN_3.play().givingHandicap(3).profile());
    assertEquals("rank_7k_3d", CoachLevel.DAN_3.play().givingHandicap(9).profile());
    assertEquals("rank_9k_5k", CoachLevel.KYU_4.play().givingHandicap(4).profile());
    assertEquals("rank_20k_17k", CoachLevel.KYU_10.play().givingHandicap(9).profile());
    HumanSlPlaySettings even = CoachLevel.DAN_3.play();
    assertSame(even, even.givingHandicap(0));
  }

  @Test
  void aStyleChangesNothingElse() {
    HumanSlPlaySettings play = CoachLevel.DAN_5.play();

    HumanSlPlaySettings fighter = play.inStyle(OpponentStyles.FIGHTER);

    assertSame(OpponentStyles.FIGHTER, fighter.style());
    assertEquals(play, fighter.inStyle(OpponentStyles.NATURAL));
    assertEquals(play.searchOverrides(), fighter.searchOverrides());
  }

  @Test
  void everySearchThreadGetsTwentyVisits() {
    for (CoachLevel level : CoachLevel.values()) {
      HumanSlPlaySettings play = level.play();
      int threads = play.searchThreads();
      assertEquals(true, threads == 1 || play.maxVisits() >= 20 * threads, level + ": " + threads);
    }
    assertEquals(8, CoachLevel.DAN_11.play().searchThreads());
  }

  @Test
  void theSearchLooksAtHumanMovesOnlyAtTheRoot() {
    Map<String, Object> settings = CoachLevel.DAN_3.play().searchOverrides();

    assertEquals("rank_3d", settings.get("humanSLProfile"));
    assertEquals(0.5, settings.get("humanSLRootExploreProbWeightless"));
    // A human network evaluation at every node would double the time of a move.
    for (String side : new String[] {"Pla", "Opp"}) {
      assertEquals(0.0, settings.get("humanSL" + side + "ExploreProbWeightless"));
      assertEquals(0.0, settings.get("humanSL" + side + "ExploreProbWeightful"));
    }
    assertEquals(false, settings.get("useNoisePruning"));
    assertEquals(false, settings.get("ignorePreRootHistory"));
  }
}
