package featurecat.lizzie.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ThisPcTest {
  @Test
  void theCountOfWindowsBeginsAnewAfterSevenWeeks() {
    assertEquals(500, ThisPc.since(1000, 1500));
    assertEquals(300, ThisPc.since(-100, 200));
    assertEquals(3_000_000_000L, ThisPc.since(0, (int) 3_000_000_000L));
  }

  @Test
  void gamesFilmsAndPresentationsFillTheScreen() {
    assertFalse(ThisPc.fills(1), "locked, or nobody signed in");
    assertTrue(ThisPc.fills(2));
    assertTrue(ThisPc.fills(3));
    assertTrue(ThisPc.fills(4));
    assertFalse(ThisPc.fills(5));
  }

  @Test
  void askingTheSystemWorksEverywhere() {
    assertTrue(ThisPc.untouchedMillis() >= 0);
    ThisPc.isScreenFull();
    ThisPc.stayAwake();
  }
}
