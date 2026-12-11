package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.gui.PerchMotion.Act;
import featurecat.lizzie.gui.PerchMotion.Clip;
import featurecat.lizzie.gui.PerchMotion.Frame;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class PerchMotionTest {
  @Test
  void everyClipEndsAndStaysOnThePerch() {
    for (Act act : Act.values()) {
      int from = 120;
      int to = act == Act.STROLL ? 60 : 120;
      Clip clip = PerchMotion.clip(act, from, to, Boolean.TRUE);
      assertTrue(clip.total > 0 && clip.total < 15_000, act + " lasts " + clip.total);
      assertTrue(clip.done(clip.total), act + " ends");
      assertEquals(to, clip.endX(), act + " ends where it should");
      for (long t = 0; t <= clip.total; t += 10) {
        int x = clip.at(t).x();
        assertTrue(x >= Math.min(from, to) && x <= Math.max(from, to), act + " at " + t);
      }
    }
  }

  @Test
  void aShiftedClipPlaysTheSameActAtTheNewPlace() {
    Clip stroll = PerchMotion.clip(Act.STROLL, 200, 120, null);
    Clip moved = stroll.shifted(-50);
    assertEquals(70, moved.endX(), "ends 50 px left of where it would have");
    for (long t = 0; t <= stroll.total; t += 20) {
      assertEquals(stroll.at(t).x() - 50, moved.at(t).x());
      assertEquals(stroll.at(t).pose(), moved.at(t).pose());
    }
    assertEquals(stroll.total, moved.total);
  }

  @Test
  void theCloudIsNeverShownCutOffByTheFloor() {
    Clip clip = PerchMotion.clip(Act.CLOUD, 100, 100, null);
    boolean floated = false;
    for (long t = 0; t <= clip.total; t += 5) {
      Frame frame = clip.at(t);
      if (frame.kit() == ClawdKit.Kit.CLOUD) {
        assertTrue(
            frame.pose().lift() >= PerchMotion.CLOUD_FLOOR,
            "the cloud at " + t + " ms is " + frame.pose().lift() + " px up");
        floated |= frame.pose().lift() > PerchMotion.CLOUD_FLOOR;
      }
    }
    assertTrue(floated, "he floats up on it");
    assertEquals(0, clip.at(clip.total).pose().lift(), "and lands on the perch again");
  }

  @Test
  void restingAndSleepingLoopUntilSomethingHappens() {
    Clip rest = PerchMotion.rest(90);
    Clip sleep = PerchMotion.sleep(90);
    assertFalse(rest.done(Long.MAX_VALUE / 2));
    assertFalse(sleep.done(Long.MAX_VALUE / 2));
    assertEquals(90, rest.at(123_456).x());
    assertEquals(90, sleep.at(123_456).x());
  }

  @Test
  void pastimesAreForWhileThePlayerIsAwayAndTheCalmOnesComeTwiceAsOften() {
    for (Act act : PerchMotion.PASTIMES) {
      assertTrue(act.pastime(), act + " is a pastime");
    }
    for (Act calm : new Act[] {Act.TEA, Act.SCROLL, Act.TAICHI, Act.CLOUD}) {
      assertEquals(2, Collections.frequency(PerchMotion.PASTIMES, calm), calm.toString());
    }
    for (Act other : new Act[] {Act.SWEEP, Act.STRETCH, Act.JUGGLE}) {
      assertEquals(1, Collections.frequency(PerchMotion.PASTIMES, other), other.toString());
    }
    assertFalse(Act.BLUNDER.pastime());
    assertFalse(Act.GLANCE.pastime());
  }
}
