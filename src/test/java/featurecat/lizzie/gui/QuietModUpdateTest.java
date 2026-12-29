package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.util.ModUpdateManifest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuietModUpdateTest {
  private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";
  private static final ModUpdateManifest.Offer OFFER =
      new ModUpdateManifest.Offer(COMMIT, "2026-12-29T12:00Z", "a".repeat(64), 3);

  @TempDir Path folder;

  private Path work;
  private Path running;
  private Path config;
  private Path target;
  private int downloads;

  @BeforeEach
  void app() throws IOException {
    work = Files.createDirectories(folder.resolve("user-data"));
    Path app = Files.createDirectories(folder.resolve("app"));
    running = Files.writeString(app.resolve("lizzie-mod-aaaaaaaaaaaa.jar"), "old");
    target = app.resolve("lizzie-mod-0123456789ab.jar");
    config =
        Files.writeString(
            app.resolve("LizzieYzy Next.cfg"),
            "[Application]\r\napp.classpath=$APPDIR\\lizzie-mod-aaaaaaaaaaaa.jar\r\n");
  }

  private QuietModUpdate update() {
    return new QuietModUpdate(work, running);
  }

  private void download(Path to) throws IOException {
    downloads++;
    Files.writeString(to, "new");
  }

  @Test
  void theNewBuildIsTheOneThatStartsNext() throws Exception {
    assertFalse(update().isReplaced());
    assertTrue(update().install(OFFER, this::download));
    assertEquals("lizzie-mod-0123456789ab.jar", ModUpdater.configuredJar(config));
    assertEquals(running, ModUpdater.previousJar(config), "the user can go back");
    assertTrue(update().isReplaced());
    assertTrue(update().install(OFFER, this::download), "it still waits for the next start");
    assertEquals(1, downloads);
    assertFalse(new QuietModUpdate(work, target).isReplaced(), "that is the new one itself");
  }

  @Test
  void aDownloadThatFailsChangesNothing() {
    assertThrows(
        IOException.class,
        () ->
            update()
                .install(
                    OFFER,
                    to -> {
                      throw new IOException("no network");
                    }));
    assertEquals(running.getFileName().toString(), ModUpdater.configuredJar(config));
  }

  @Test
  void aBuildThatDoesNotStartIsTakenBackAndNotTriedAgain() throws Exception {
    assertTrue(update().install(OFFER, this::download));
    update().undo();
    assertEquals(running.getFileName().toString(), ModUpdater.configuredJar(config));
    assertNull(ModUpdater.previousJar(config), "nobody goes back to the broken one");
    assertFalse(update().install(OFFER, this::download));
    update().undo();
    String later = "ff".repeat(20);
    assertTrue(
        update().install(new ModUpdateManifest.Offer(later, "", "b".repeat(64), 3), this::download),
        "the one after it is");
  }

  @Test
  void aBuildTheUserWentBackFromStaysAway() throws Exception {
    QuietModUpdate.skip(work, COMMIT);
    assertFalse(update().install(OFFER, this::download));
    assertEquals(0, downloads);
  }

  @Test
  void onlyThePackagedAppIsUpdated() throws Exception {
    QuietModUpdate own = new QuietModUpdate(work, null);
    assertFalse(own.install(OFFER, this::download));
    assertFalse(own.isReplaced());
    own.undo();
    assertFalse(update().run(), "a build of somebody's own stays as it is");
    Files.delete(config);
    assertFalse(update().install(OFFER, this::download));
  }
}
