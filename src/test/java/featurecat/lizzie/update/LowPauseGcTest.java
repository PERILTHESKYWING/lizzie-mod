package featurecat.lizzie.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LowPauseGcTest {
  private static final String CFG =
      "[Application]\r\napp.mainjar=$APPDIR\\lizzie-mod-abc1234.jar\r\n"
          + "app.mainclass=featurecat.lizzie.Lizzie\r\n\r\n[JavaOptions]\r\n"
          + "java-options=-Xshare:auto\r\njava-options=-XX:MaxRAMPercentage=50.0\r\n";

  @Test
  void optionsJoinTheJavaOptionsSectionKeepingLineEndings() {
    String out = LowPauseGc.withOptions(CFG);
    assertTrue(
        out.endsWith(
            "java-options=-XX:MaxRAMPercentage=50.0\r\n"
                + "java-options=-XX:+UseZGC\r\njava-options=-XX:+ZGenerational\r\n"));
    assertTrue(out.startsWith("[Application]\r\napp.mainjar="));
    assertTrue(LowPauseGc.hasOptions(out));
    assertFalse(LowPauseGc.hasOptions(CFG));
  }

  @Test
  void aConfigWithoutJavaOptionsGetsTheSection() {
    String out = LowPauseGc.withOptions("[Application]\napp.mainjar=x.jar\n");
    assertEquals(
        "[Application]\napp.mainjar=x.jar\n[JavaOptions]\n"
            + "java-options=-XX:+UseZGC\njava-options=-XX:+ZGenerational\n",
        out);
  }

  @Test
  void onlyARuntimeThatStartsWithTheOptionsGetsThem(@TempDir Path root) throws Exception {
    Path app = Files.createDirectories(root.resolve("app"));
    Path jar = Files.writeString(app.resolve("lizzie-mod-abc1234.jar"), "jar");
    Path cfg = Files.writeString(app.resolve("LizzieYzy Next.cfg"), CFG);

    assertFalse(LowPauseGc.ensure(jar, null), "no runtime: nothing changes");
    assertFalse(LowPauseGc.ensure(jar, root.resolve("missing-java.exe")));
    assertEquals(CFG, Files.readString(cfg, StandardCharsets.ISO_8859_1));
    assertFalse(Files.exists(app.resolve("LizzieYzy Next.cfg.low-pause-gc")), "tried again later");
  }

  @Test
  void theThisJvmsOwnJavaAcceptsTheOptionsAndTheChangeHappensOnce(@TempDir Path root)
      throws Exception {
    Path java = Path.of(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java");
    Path app = Files.createDirectories(root.resolve("app"));
    Path jar = Files.writeString(app.resolve("lizzie-mod-abc1234.jar"), "jar");
    Path cfg = Files.writeString(app.resolve("LizzieYzy Next.cfg"), CFG);

    assertTrue(LowPauseGc.ensure(jar, java));
    String once = Files.readString(cfg, StandardCharsets.ISO_8859_1);
    assertTrue(once.contains("java-options=-XX:+UseZGC"));
    Files.writeString(cfg, CFG); // the user removed them again
    assertFalse(LowPauseGc.ensure(jar, java), "removed options stay removed");
    assertEquals(CFG, Files.readString(cfg, StandardCharsets.ISO_8859_1));
  }

  @Test
  void aCollectorChosenByHandIsLeftAloneSoTheAppStillStarts(@TempDir Path root) throws Exception {
    // ZGC next to another collector: "Multiple garbage collectors selected", the JVM won't start
    Path java = Path.of(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java");
    Path app = Files.createDirectories(root.resolve("app"));
    Path jar = Files.writeString(app.resolve("lizzie-mod-abc1234.jar"), "jar");
    for (String gc :
        new String[] {"-XX:+UseParallelGC", "-XX:+UseSerialGC", "-XX:+UseShenandoahGC"}) {
      String chosen = CFG + "java-options=" + gc + "\r\n";
      Path cfg = Files.writeString(app.resolve("LizzieYzy Next.cfg"), chosen);
      Files.deleteIfExists(app.resolve("LizzieYzy Next.cfg.low-pause-gc"));

      assertTrue(LowPauseGc.hasOptions(chosen), gc);
      assertFalse(LowPauseGc.ensure(jar, java), gc);
      assertEquals(chosen, Files.readString(cfg, StandardCharsets.ISO_8859_1), gc);
    }
  }

  private static boolean isWindows() {
    return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
  }
}
