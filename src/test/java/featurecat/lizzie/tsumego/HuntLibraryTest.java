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
import org.junit.jupiter.api.Test;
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
