package featurecat.lizzie.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StartupClassCacheTest {
  private static final String CFG =
      "[Application]\r\napp.mainjar=$APPDIR\\lizzie-mod-abc1234.jar\r\n"
          + "app.mainclass=featurecat.lizzie.Lizzie\r\n\r\n[JavaOptions]\r\n"
          + "java-options=-Xshare:auto\r\njava-options=-XX:MaxRAMPercentage=50.0\r\n"
          + "java-options=-Dlizzie.next.version=1.0\r\njava-options=-XX:+UseZGC\r\n";

  @Test
  void optionsNameAnArchiveInTheAppFolder() {
    String out = StartupClassCache.withOptions(CFG);
    assertTrue(
        out.endsWith(
            "java-options=-XX:+UseZGC\r\njava-options=-XX:+AutoCreateSharedArchive\r\n"
                + "java-options=-XX:SharedArchiveFile=$APPDIR\\lizzie-classes.jsa\r\n"));
    assertTrue(StartupClassCache.hasOptions(out));
    assertFalse(StartupClassCache.hasOptions(CFG));
    assertTrue(StartupClassCache.hasOptions(CFG + "java-options=-Xshare:off\r\n"));
  }

  @Test
  void theCollectorAndHeapOptionsDecideTheBaseArchiveSoTheyAreKept() {
    assertEquals(
        List.of("-XX:MaxRAMPercentage=50.0", "-XX:+UseZGC"),
        StartupClassCache.jvmOptions(
            CFG
                + "java-options=-XX:SharedArchiveFile=$APPDIR\\x.jsa\r\n[Other]\r\n-XX:+Ignored\r\n"));
  }

  @Test
  void missingBaseArchivesAreWrittenOnceForBothPointerModes(@TempDir Path server) throws Exception {
    Path java = thisJava();
    assertTrue(StartupClassCache.ensureBaseArchives(java, server));
    Path coops = server.resolve(StartupClassCache.BASE_ARCHIVE);
    Path noCoops = server.resolve(StartupClassCache.BASE_ARCHIVE_NO_COOPS);
    assertTrue(Files.size(coops) > 1_000_000, "default collector archive");
    assertTrue(Files.size(noCoops) > 1_000_000, "ZGC archive");

    FileTime before = FileTime.fromMillis(0);
    Files.setLastModifiedTime(coops, before);
    Files.setLastModifiedTime(noCoops, before);
    assertTrue(StartupClassCache.ensureBaseArchives(java, server));
    assertEquals(before, Files.getLastModifiedTime(coops), "not written again");
    assertEquals(before, Files.getLastModifiedTime(noCoops), "not written again");
  }

  @Test
  void theOptionsAreAddedOnceAndOptionsRemovedByHandStayRemoved(@TempDir Path root)
      throws Exception {
    Path app = Files.createDirectories(root.resolve("app"));
    Path jar = Files.writeString(app.resolve("lizzie-mod-abc1234.jar"), "jar");
    Path cfg = Files.writeString(app.resolve("LizzieYzy Next.cfg"), CFG);
    Path server = baseArchivesPresent(root);

    assertTrue(StartupClassCache.ensure(jar, thisJava(), server));
    assertEquals(
        StartupClassCache.withOptions(CFG), Files.readString(cfg, StandardCharsets.ISO_8859_1));
    try (var files = Files.list(app)) {
      assertEquals(
          List.of("LizzieYzy Next.cfg", "LizzieYzy Next.cfg.class-cache", "lizzie-mod-abc1234.jar"),
          files.map(p -> p.getFileName().toString()).sorted().toList(),
          "the probe archive is removed");
    }

    Files.writeString(cfg, CFG); // the user removed them again
    assertFalse(StartupClassCache.ensure(jar, thisJava(), server));
    assertEquals(CFG, Files.readString(cfg, StandardCharsets.ISO_8859_1));
  }

  @Test
  void aRuntimeWithoutItsBaseArchivesAndAReadOnlyFolderIsLeftAlone(@TempDir Path root)
      throws Exception {
    Path app = Files.createDirectories(root.resolve("app"));
    Path jar = Files.writeString(app.resolve("lizzie-mod-abc1234.jar"), "jar");
    Path cfg = Files.writeString(app.resolve("LizzieYzy Next.cfg"), CFG);
    Path server = Files.createDirectories(root.resolve("runtime/lib/server"));
    // Windows cannot make a folder read-only, and root may write anywhere: nothing to check there
    assumeTrue(server.toFile().setWritable(false) && !Files.isWritable(server));
    try {
      assertFalse(StartupClassCache.ensure(jar, thisJava(), server));
      assertEquals(CFG, Files.readString(cfg, StandardCharsets.ISO_8859_1));
      assertFalse(Files.exists(app.resolve("LizzieYzy Next.cfg.class-cache")), "tried again");
    } finally {
      server.toFile().setWritable(true);
    }
  }

  @Test
  void aConfigThatAlreadyChoosesSharingIsLeftAlone(@TempDir Path root) throws Exception {
    Path app = Files.createDirectories(root.resolve("app"));
    Path jar = Files.writeString(app.resolve("lizzie-mod-abc1234.jar"), "jar");
    String chosen = CFG + "java-options=-Xshare:off\r\n";
    Path cfg = Files.writeString(app.resolve("LizzieYzy Next.cfg"), chosen);

    assertFalse(StartupClassCache.ensure(jar, thisJava(), baseArchivesPresent(root)));
    assertEquals(chosen, Files.readString(cfg, StandardCharsets.ISO_8859_1));
  }

  @Test
  void aReadOnlyArchiveCanBeDeleted(@TempDir Path root) throws Exception {
    Path archive = Files.writeString(root.resolve("probe.jsa"), "archive");
    assertTrue(archive.toFile().setReadOnly());
    StartupClassCache.deleteArchive(archive);
    assertFalse(Files.exists(archive));
    StartupClassCache.deleteArchive(archive); // already gone
  }

  private static Path baseArchivesPresent(Path root) throws Exception {
    Path server = Files.createDirectories(root.resolve("runtime/lib/server"));
    Files.writeString(server.resolve(StartupClassCache.BASE_ARCHIVE), "present");
    Files.writeString(server.resolve(StartupClassCache.BASE_ARCHIVE_NO_COOPS), "present");
    return server;
  }

  private static Path thisJava() {
    boolean windows =
        System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
    return Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java");
  }
}
