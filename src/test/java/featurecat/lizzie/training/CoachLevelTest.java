package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class CoachLevelTest {
  @Test
  void theScaleRunsFromTenKyuToElevenDanWithEveryHalfStep() {
    CoachLevel[] levels = CoachLevel.values();

    assertEquals(31, levels.length);
    assertEquals(CoachLevel.KYU_10, levels[0]);
    assertEquals(CoachLevel.DAN_11, levels[levels.length - 1]);
    assertEquals(CoachLevel.STRONG_DAN_1, CoachLevel.at(CoachLevel.DAN_1.ordinal() + 1));
    assertEquals(CoachLevel.KYU_10, CoachLevel.at(-5));
    assertEquals(CoachLevel.DAN_11, CoachLevel.at(99));
  }

  @Test
  void eachLevelCarriesItsRowOfTheRankTable() {
    assertEquals("17-18K", CoachLevel.KYU_10.fox());
    assertEquals("1K", CoachLevel.KYU_1.fox());
    assertEquals("1-2D", CoachLevel.STRONG_DAN_1.fox());
    assertEquals("3D", CoachLevel.DAN_3.fox());
    assertEquals(CoachLevel.Grade.AMATEUR_DAN, CoachLevel.DAN_3.grade());
    assertEquals(3, CoachLevel.DAN_3.gradeNumber());
    assertEquals(6, CoachLevel.DAN_9.gradeNumber());
    assertEquals(CoachLevel.Grade.TOP_AMATEUR, CoachLevel.STRONG_DAN_9.grade());
    assertEquals(CoachLevel.Grade.PRO, CoachLevel.DAN_10.grade());
    assertEquals(CoachLevel.Grade.TOP_PRO, CoachLevel.STRONG_DAN_10.grade());
    assertEquals("10D", CoachLevel.DAN_11.fox());
    assertEquals(CoachLevel.Grade.BEYOND_TOP_PRO, CoachLevel.DAN_11.grade());
  }

  @Test
  void everyLevelUpToNineDanPlaysTheProfileOfItsOwnFoxRank() {
    for (CoachLevel level : CoachLevel.values()) {
      if (level.ordinal() > CoachLevel.STRONG_DAN_9.ordinal()) {
        continue;
      }
      // "17-18K" plays as 17k, "3D" and the half step "3-4D" as 3d.
      String rank = level.fox().toLowerCase(Locale.ROOT);
      String number = rank.replaceAll("[-kd].*", "");
      String expected = "rank_" + number + rank.charAt(rank.length() - 1);
      assertEquals(expected, level.play().profile(), level.name());
    }
  }

  @Test
  void aHalfStepIsTheSameRankWithFewerMisreadings() {
    for (CoachLevel level : CoachLevel.values()) {
      if (level.strong() && level.rank() <= 9) {
        HumanSlPlaySettings plain = CoachLevel.at(level.ordinal() - 1).play();
        assertEquals(plain.profile(), level.play().profile(), level.name());
        assertTrue(level.play().piklLambda() < plain.piklLambda(), level.name());
      }
    }
  }

  @Test
  void strongerLevelsNeverSearchLess() {
    int visits = 0;
    for (CoachLevel level : CoachLevel.values()) {
      assertTrue(level.play().maxVisits() >= visits, level.name());
      visits = level.play().maxVisits();
    }
    assertEquals(400, CoachLevel.DAN_11.play().maxVisits());
  }

  @Test
  void onlyTheTwoBiggestSearchesGetMoreTimePerMove() {
    for (CoachLevel level : CoachLevel.values()) {
      boolean big = level.play().maxVisits() >= 200;
      assertEquals(big ? 2 : 1, level.play().moveTimeFactor(), level.name());
    }
    assertEquals(2, CoachLevel.STRONG_DAN_10.play().moveTimeFactor());
    assertEquals(2, CoachLevel.DAN_11.play().moveTimeFactor());
  }

  @Test
  void olderRankNumbersBecomeThePlainLevel() {
    assertEquals(CoachLevel.DAN_3, CoachLevel.forRank(3, true));
    assertEquals(CoachLevel.DAN_11, CoachLevel.forRank(99, true));
    assertEquals(CoachLevel.DAN_1, CoachLevel.forRank(0, true));
    assertEquals(CoachLevel.KYU_7, CoachLevel.forRank(7, false));
    assertEquals(CoachLevel.KYU_10, CoachLevel.forRank(20, false));
  }

  @Test
  void aSavedNameComesBackOrFallsBack() {
    assertEquals(CoachLevel.STRONG_DAN_7, CoachLevel.named("STRONG_DAN_7", CoachLevel.DEFAULT));
    assertEquals(CoachLevel.DEFAULT, CoachLevel.named("DAN_12", CoachLevel.DEFAULT));
    assertEquals(CoachLevel.DEFAULT, CoachLevel.named(null, CoachLevel.DEFAULT));
  }
}
