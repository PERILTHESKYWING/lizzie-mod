package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PointsTest {
  @Test
  void playingAtOnesOwnLevelIsWorthTheSameForEveryone() {
    assertEquals(Points.EVEN, Points.of(-3, -3, 0));
    assertEquals(Points.EVEN, Points.of(9, 9, -1));
    assertEquals(Points.EVEN + Points.WIN, Points.of(4, 4, 1));
  }

  @Test
  void aBetterGameIsWorthMoreWithinLimits() {
    assertTrue(Points.of(6, 4, -1) > Points.of(4, 4, 1));
    assertEquals(Points.MOST + Points.WIN, Points.of(12, 1, 1));
    assertEquals(Points.LEAST, Points.of(-9, 5, -1));
  }
}
