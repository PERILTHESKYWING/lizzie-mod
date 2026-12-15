package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
    for (Thread t : Thread.getAllStackTraces().keySet()) {
      assertFalse(t.getName().matches("tsumego-hunt(-\\d+)?") && t.isAlive(), t.getName());
    }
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
  }
}
