package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

class HuntLibraryTest {
  private static HuntLibrary library(Path dir) {
    return new HuntLibrary(
        dir,
        () -> {
          throw new IOException("no engine in this test");
        },
        f -> "",
        TrapHunt.Settings.standard());
  }

  @Test
  void theResumeWishOutlivesTheLibraryUntilTheUserStops(@TempDir Path dir) {
    HuntLibrary first = library(dir);
    assertFalse(first.resumeWanted());
    first.setResumeWanted(true);
    first.setResumeWanted(true);
    assertTrue(Files.exists(dir.resolve(HuntLibrary.RESUME_MARK)));
    // The next app run sees it.
    HuntLibrary next = library(dir);
    assertTrue(next.resumeWanted());
    next.setResumeWanted(false);
    assertFalse(library(dir).resumeWanted());
  }

  @Test
  void aProblemFoundAgainOrMirroredIsSavedOnce(@TempDir Path dir) throws IOException {
    HuntLibrary library = library(dir);
    int n = ShapeMiner.SIZE;
    byte[] stones = new byte[n * n];
    stones[1] = TsumegoPosition.WHITE;
    stones[2] = TsumegoPosition.BLACK;
    stones[n] = TsumegoPosition.BLACK;
    stones[n + 1] = TsumegoPosition.BLACK;
    byte[] mirror = new byte[n * n];
    for (int p = 0; p < mirror.length; p++) {
      mirror[(p % n) * n + p / n] = stones[p];
    }
    library.save(found(stones, true), "near");
    library.save(found(mirror, true), "near");
    library.save(found(stones, true), "near");
    assertEquals(1, count(dir.resolve("near")));
    // To live instead of to kill is another problem.
    library.save(found(stones, false), "near");
    assertEquals(2, count(dir.resolve("near")));
    // A near miss found again as a problem goes to new/ all the same.
    library.save(found(stones, true), "new");
    assertEquals(1, count(dir.resolve("new")));
  }

  @Test
  void aProblemFromAnEarlierRunOfTheAppIsNotSavedAgain(@TempDir Path dir) throws IOException {
    int n = ShapeMiner.SIZE;
    byte[] stones = new byte[n * n];
    stones[1] = TsumegoPosition.WHITE;
    stones[n] = TsumegoPosition.BLACK;
    byte[] moved = stones.clone();
    moved[n + 4] = TsumegoPosition.WHITE;
    assertTrue(library(dir).save(fromSample(stones, stones, 5, 6, 7), "new"));

    HuntLibrary next = library(dir);
    assertFalse(next.save(fromSample(stones, stones, 5, 6, 7), "new"), "the same problem");
    assertFalse(next.save(fromSample(moved, stones, 5, 6, 7), "new"), "the same tesuji");
    assertTrue(next.save(found(stones, false), "new"));
    assertEquals(2, count(dir.resolve("new")));
  }

  @Test
  void theSameTesujiFromTheSameSampleWithAStoneMovedIsSavedOnce(@TempDir Path dir)
      throws IOException {
    HuntLibrary library = library(dir);
    int n = ShapeMiner.SIZE;
    byte[] sample = new byte[n * n];
    sample[2] = TsumegoPosition.BLACK;
    byte[] one = sample.clone();
    one[n + 3] = TsumegoPosition.WHITE;
    byte[] other = sample.clone();
    other[n + 4] = TsumegoPosition.WHITE;
    library.save(fromSample(one, sample, 5, 6, 7, 8), "new");
    library.save(fromSample(other, sample, 5, 6, 7, 9), "new");
    assertEquals(1, count(dir.resolve("new")), "same answer and start: the same problem");
    library.save(fromSample(other, sample, 5, 7, 6), "new");
    assertEquals(2, count(dir.resolve("new")), "another line");
    byte[] third = sample.clone();
    third[n + 5] = TsumegoPosition.WHITE;
    library.save(fromSample(third, sample.clone(), 4, 6, 7), "new");
    assertEquals(3, count(dir.resolve("new")), "another answer");
  }

  private static TrapHunt.Found fromSample(byte[] stones, byte[] sample, int... line) {
    TrapHunt.Found f =
        new TrapHunt.Found(
            stones,
            TsumegoPosition.BLACK,
            true,
            line[0],
            -1,
            0.1f,
            line,
            List.of(),
            List.of(),
            false);
    f.origin = sample;
    f.fromSample = true;
    return f;
  }

  private static TrapHunt.Found found(byte[] stones, boolean kill) {
    return new TrapHunt.Found(
        stones,
        TsumegoPosition.BLACK,
        kill,
        0,
        -1,
        0.1f,
        new int[] {0},
        List.of(),
        List.of(),
        false);
  }

  private static long count(Path dir) throws IOException {
    try (java.util.stream.Stream<Path> files = Files.list(dir)) {
      return files.count();
    }
  }

  @Test
  @Timeout(60)
  void stoppingIsToldApartFromRunningUntilTheEngineIsDone(@TempDir Path dir) throws Exception {
    CountDownLatch busy = new CountDownLatch(1);
    CountDownLatch ended = new CountDownLatch(1);
    HuntLibrary lib =
        new HuntLibrary(
            dir,
            () -> {
              while (busy.getCount() > 0) { // an engine that does not mind the interrupt
                try {
                  busy.await();
                } catch (InterruptedException e) {
                  // still starting
                }
              }
              throw new IOException("stopped while starting");
            },
            f -> "",
            TrapHunt.Settings.standard());
    assertFalse(lib.stopping());
    lib.start((stats, found, error) -> ended.countDown());
    assertTrue(lib.running() && !lib.stopping());
    lib.stop();
    assertTrue(lib.running() && lib.stopping());
    busy.countDown();
    assertTrue(ended.await(30, TimeUnit.SECONDS));
    assertFalse(lib.running() || lib.stopping());
  }

  @Test
  @Timeout(60)
  void anEngineThatStopsEndsEveryLoopWithItsReason(@TempDir Path dir) throws Exception {
    // KataGo that takes every query and never answers: each loop's first question fails.
    KataGoJudge.Link silent =
        new KataGoJudge.Link() {
          @Override
          public void send(String line) {}

          @Override
          public String receive() {
            return null;
          }

          @Override
          public void close() {}
        };
    HuntLibrary lib =
        new HuntLibrary(dir, () -> new KataGoJudge(silent), f -> "", TrapHunt.Settings.standard());
    lib.setLoops(3);
    CountDownLatch ended = new CountDownLatch(1);
    AtomicReference<String> reason = new AtomicReference<>();
    lib.start(
        (stats, found, error) -> {
          if (error != null) {
            reason.set(error);
            ended.countDown();
          }
        });
    assertTrue(ended.await(30, TimeUnit.SECONDS));
    assertTrue(reason.get().contains("KataGo stopped answering"), reason.get());
    for (int i = 0; i < 100 && lib.running(); i++) {
      Thread.sleep(10);
    }
    assertFalse(lib.running());
    // The worker reports the reason in its last lines, so it may still be ending: wait for it.
    for (int i = 0; i < 300 && huntThreadAlive(); i++) {
      Thread.sleep(10);
    }
    for (Thread t : Thread.getAllStackTraces().keySet()) {
      assertFalse(t.getName().matches("tsumego-hunt(-\\d+)?") && t.isAlive(), t.getName());
    }
  }

  private static boolean huntThreadAlive() {
    for (Thread t : Thread.getAllStackTraces().keySet()) {
      if (t.getName().matches("tsumego-hunt(-\\d+)?") && t.isAlive()) {
        return true;
      }
    }
    return false;
  }

  @Test
  void newSamplesChangeTheWallsWithoutARestart(@TempDir Path dir) {
    HuntLibrary lib = library(dir);
    Random random = new Random(3);
    List<ShapeMiner.Start> sketched = lib.currentWalls(random);
    assertSame(sketched, lib.currentWalls(random), "unchanged samples keep the walls");
    // Black shut in a top-right corner by White, 25 empty points inside.
    String[] rows = {
      "...OX.....",
      "...OX.....",
      "...OX.....",
      "...OX.....",
      "...OX.....",
      "...OXXXXXX",
      "...OOOOOOO",
      "..........",
      "..........",
      ".........."
    };
    List<byte[]> boards = ShapeMiner.parseSamples(List.of(String.join("/", rows)));
    List<ShapeMiner.Start> expected = ShapeMiner.walls(boards, HuntLibrary.MIN_ROOM);
    assertFalse(expected.isEmpty());
    lib.setSamples(boards);
    List<ShapeMiner.Start> fromSamples = lib.currentWalls(random);
    assertNotSame(sketched, fromSamples);
    assertEquals(expected.size(), fromSamples.size());
    assertSame(fromSamples, lib.currentWalls(random));
    // What the hunt learns about the samples' shapes lasts until the samples change.
    SeedPool pool = lib.currentSeeds(random);
    assertFalse(pool.isEmpty());
    assertSame(pool, lib.currentSeeds(random));
    lib.setSamples(new ArrayList<>(boards));
    assertNotSame(pool, lib.currentSeeds(random));
  }
}
