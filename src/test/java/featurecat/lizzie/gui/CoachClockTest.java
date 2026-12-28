package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class CoachClockTest {
  @Test
  void oneSidesClockRunsAtATimeAndNoneOnceTheGameIsOver() {
    AtomicLong now = new AtomicLong(1_000_000L);
    CoachClock clock = new CoachClock(now::get);
    now.addAndGet(500L); // nobody's clock ran before the game
    clock.run(CoachClock.Side.HUMAN);
    now.addAndGet(3_000L);
    assertEquals(3_000L, clock.elapsed(CoachClock.Side.HUMAN));
    assertEquals(0L, clock.elapsed(CoachClock.Side.AI));

    clock.run(CoachClock.Side.AI);
    now.addAndGet(2_000L);
    clock.run(CoachClock.Side.AI);
    now.addAndGet(1_000L);
    clock.run(CoachClock.Side.NOBODY);
    now.addAndGet(60_000L);

    assertEquals(3_000L, clock.elapsed(CoachClock.Side.HUMAN));
    assertEquals(3_000L, clock.elapsed(CoachClock.Side.AI));
  }
}
