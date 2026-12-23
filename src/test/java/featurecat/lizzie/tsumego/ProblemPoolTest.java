package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProblemPoolTest {
  @TempDir Path dir;

  @Test
  void refillFillsUpToTheTargetAndTakeHandsThemOutOldestFirst() throws Exception {
    AtomicInteger made = new AtomicInteger();
    ProblemPool pool =
        new ProblemPool(dir, 3, (cancelled, done) -> "(;C[" + made.incrementAndGet() + "])");
    assertNull(pool.take());
    pool.refill();
    pool.awaitFiller(10_000);
    assertEquals(3, pool.ready());
    assertEquals(3, made.get());
    assertEquals("(;C[1])", pool.take());
    assertEquals("(;C[2])", pool.take());
    assertEquals(1, pool.ready());
    // A new pool on the same folder still has what was left: problems survive a restart.
    ProblemPool again = new ProblemPool(dir, 3, (cancelled, done) -> null);
    assertEquals("(;C[3])", again.take());
    assertNull(again.take());
  }

  @Test
  void makeNowReturnsTheFirstProblemAndStopsTheOtherWorkers() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    AtomicInteger stoppedEarly = new AtomicInteger();
    ProblemPool pool =
        new ProblemPool(
            dir,
            3,
            (cancelled, done) -> {
              if (calls.incrementAndGet() == 1) {
                done.accept(1);
                return "(;C[first])";
              }
              // The others only stop once the first result is in.
              while (!cancelled.getAsBoolean()) {
                Thread.onSpinWait();
              }
              stoppedEarly.incrementAndGet();
              return null;
            });
    assertEquals("(;C[first])", pool.makeNow(3, () -> false, n -> {}));
    assertEquals(2, stoppedEarly.get());
    assertEquals(0, pool.ready());
  }

  @Test
  void theBackgroundThreadGivesWayToMakeNow() throws Exception {
    CountDownLatch fillerStarted = new CountDownLatch(1);
    CountDownLatch fillerStopped = new CountDownLatch(1);
    ProblemPool pool =
        new ProblemPool(
            dir,
            3,
            (cancelled, done) -> {
              if (!Thread.currentThread().getName().equals("tsumego-pool")) {
                // The background thread only gives way while the urgent problem is being made.
                await(fillerStopped);
                return "(;C[now])";
              }
              fillerStarted.countDown();
              while (!cancelled.getAsBoolean()) {
                Thread.onSpinWait();
              }
              fillerStopped.countDown();
              return null;
            });
    pool.refill();
    assertTrue(fillerStarted.await(10, TimeUnit.SECONDS));
    assertEquals("(;C[now])", pool.makeNow(1, () -> false, n -> {}));
    assertEquals(
        0, fillerStopped.getCount(), "the background thread stopped for the urgent problem");
    pool.awaitFiller(10_000);
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  @Test
  void halfWrittenFilesFromAStoppedProgramAreSwept() throws Exception {
    Path old = dir.resolve("p1.tmp");
    Path fresh = dir.resolve("p2.tmp");
    Files.write(old, new byte[] {1});
    Files.write(fresh, new byte[] {1});
    Files.setLastModifiedTime(old, FileTime.fromMillis(System.currentTimeMillis() - 3_600_000));
    ProblemPool pool = new ProblemPool(dir, 3, (cancelled, done) -> null);
    assertEquals(0, pool.ready());
    assertFalse(Files.exists(old));
    assertTrue(Files.exists(fresh), "a file another program may still be writing stays");
  }

  @Test
  void makeNowGivesNothingWhenCancelled() throws Exception {
    ProblemPool pool =
        new ProblemPool(
            dir,
            3,
            (cancelled, done) -> {
              while (!cancelled.getAsBoolean()) {
                Thread.onSpinWait();
              }
              return null;
            });
    long start = System.nanoTime();
    assertNull(pool.makeNow(2, () -> System.nanoTime() - start > 50_000_000L, n -> {}));
  }

  @Test
  void closeStopsTheBackgroundThread() throws Exception {
    ProblemPool pool =
        new ProblemPool(
            dir,
            3,
            (cancelled, done) -> {
              while (!cancelled.getAsBoolean()) {
                Thread.onSpinWait();
              }
              return null;
            });
    pool.refill();
    pool.close();
    long start = System.nanoTime();
    pool.awaitFiller(10_000);
    assertTrue(System.nanoTime() - start < 5_000_000_000L, "the filler should stop at once");
    assertEquals(0, pool.ready());
  }
}
