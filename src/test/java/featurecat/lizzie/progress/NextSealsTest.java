package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NextSealsTest {
  private static List<MyGame> games(int... outcomes) {
    List<MyGame> games = new ArrayList<>();
    for (int i = 0; i < outcomes.length; i++) {
      games.add(Games.mine(i, LocalDate.of(2026, 12, 1).plusDays(i), 2, 2, outcomes[i], "B+R"));
    }
    return games;
  }

  @Test
  void theNextGradeStandsFirst() {
    List<NextSeals.Goal> goals =
        NextSeals.of(EnumSet.of(Seal.DAN_1), 1.7, -4, games(1, -1, 1, 1), 5, 3);
    assertEquals(Seal.DAN_2, goals.get(0).seal());
    assertEquals(0.7, goals.get(0).share(), 1e-9);
    assertEquals(Seal.DAYS_7, goals.get(1).seal());
    assertEquals(5, goals.get(1).have());
    assertEquals(Seal.WINS_3, goals.get(2).seal());
    assertEquals(2, goals.get(2).have());
  }

  @Test
  void theWayToTheFirstDanIsCountedFromTheFirstGame() {
    NextSeals.Goal goal = NextSeals.of(Set.of(), -3, -5, games(-1), 0, 1).get(0);
    assertEquals(Seal.DAN_1, goal.seal());
    assertEquals(2 / 6.0, goal.share(), 1e-9);
    // nothing is taken away for a bad start
    assertEquals(0, NextSeals.of(Set.of(), -6, -5, games(-1), 0, 1).get(0).share(), 1e-9);
  }

  @Test
  void anUnsureLevelNamesNoDan() {
    for (NextSeals.Goal g : NextSeals.of(Set.of(), Double.NaN, -5, games(1), 0, 9)) {
      assertEquals(0, g.seal().dan());
    }
  }

  @Test
  void everythingEarnedLeavesNothing() {
    assertTrue(NextSeals.of(EnumSet.allOf(Seal.class), 9.5, 2, games(1), 1, 3).isEmpty());
  }
}
