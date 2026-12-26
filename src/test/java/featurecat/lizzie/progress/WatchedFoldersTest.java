package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WatchedFoldersTest {
  @TempDir Path dir;

  @Test
  void foldersAreKeptOnceWithWhenTheyWereLookedAt() throws IOException {
    Path kifus = Files.createDirectory(dir.resolve("kifus"));
    WatchedFolders all = WatchedFolders.open(dir.resolve("progress"));
    all.looked(kifus, 10);
    all.looked(dir.resolve("gone"), 11);
    all.looked(dir.resolve("x").resolve("..").resolve("kifus"), 20);

    WatchedFolders again = WatchedFolders.open(dir.resolve("progress"));
    assertEquals(2, again.all().size());
    assertEquals("kifus", again.all().get(0).name());
    assertEquals(20, again.all().get(0).seen());
    assertTrue(again.all().get(0).there());
    assertFalse(again.all().get(1).there());

    again.forget(dir.resolve("gone"));
    assertEquals(1, WatchedFolders.open(dir.resolve("progress")).all().size());
  }

  @Test
  void aBrokenFileIsAnEmptyList() throws IOException {
    Files.writeString(dir.resolve(WatchedFolders.FILE), "{\"folders\":[{}");
    assertTrue(WatchedFolders.open(dir).all().isEmpty());
  }
}
