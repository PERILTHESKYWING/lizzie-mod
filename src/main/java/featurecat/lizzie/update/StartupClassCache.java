package featurecat.lizzie.update;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lets the Windows app start faster by keeping the classes it loads in a class data sharing archive
 * (AppCDS) that the next start maps from disk instead of loading and verifying thousands of classes
 * again.
 *
 * <p>The runtime that jpackage links for the app has no CDS archive at all, so even the JDK's own
 * classes are loaded from scratch on every start, and Java's {@code -XX:+AutoCreateSharedArchive}
 * refuses to work without one. This class therefore (1) writes the two base archives into the
 * runtime ({@code runtime\lib\server\classes.jsa} for the default collector and {@code
 * classes_nocoops.jsa} for ZGC, see {@link LowPauseGc}) once, and (2) adds {@link #OPTIONS} to the
 * launcher config, after checking that the runtime starts with them. Java then writes {@code
 * app\lizzie-classes.jsa} when the app exits and maps it on the next start; after an update to
 * another program file it notices the change and writes a new one by itself.
 *
 * <p>Like {@link LowPauseGc} the options are added only once (a marker next to the config remembers
 * it), so options removed by hand stay removed. A folder that cannot be written is left alone.
 */
public final class StartupClassCache {
  private static final Logger LOGGER = LoggerFactory.getLogger(StartupClassCache.class);
  static final String ARCHIVE_NAME = "lizzie-classes.jsa";
  static final List<String> OPTIONS =
      List.of("-XX:+AutoCreateSharedArchive", "-XX:SharedArchiveFile=$APPDIR\\" + ARCHIVE_NAME);
  static final String MARKER_SUFFIX = ".class-cache";
  static final String BASE_ARCHIVE = "classes.jsa";
  static final String BASE_ARCHIVE_NO_COOPS = "classes_nocoops.jsa";
  private static final long DUMP_TIMEOUT_SECONDS = 180;

  private StartupClassCache() {}

  /**
   * Makes sure the runtime next to {@code jar} has its base archives and the launcher config the
   * options. Returns true when the config was changed.
   */
  static boolean ensure(Path jar, Path java) {
    return java != null && ensure(jar, java, serverDirOf(java));
  }

  static boolean ensure(Path jar, Path java, Path serverDir) {
    Path cfg = LowPauseGc.launcherConfig(jar);
    if (cfg == null || java == null || !Files.isRegularFile(java)) return false;
    if (serverDir == null || !ensureBaseArchives(java, serverDir)) return false;
    Path marker = cfg.resolveSibling(cfg.getFileName() + MARKER_SUFFIX);
    if (Files.exists(marker)) return false;
    try {
      String text = Files.readString(cfg, StandardCharsets.ISO_8859_1);
      if (hasOptions(text)) {
        Files.writeString(marker, "present\n");
        return false;
      }
      Path appDir = cfg.getParent();
      if (appDir == null || !Files.isWritable(appDir)) return false;
      Path probe = Files.createTempFile(appDir, "class-cache-probe", ".jsa");
      boolean accepted;
      try {
        Files.deleteIfExists(probe);
        accepted = runtimeAccepts(java, jvmOptions(text), probe);
      } finally {
        deleteArchive(probe);
      }
      if (!accepted) return false;
      String updated = withOptions(text);
      Path tmp = cfg.resolveSibling(cfg.getFileName() + ".cds.tmp");
      Files.write(tmp, updated.getBytes(StandardCharsets.ISO_8859_1));
      Files.move(tmp, cfg, StandardCopyOption.REPLACE_EXISTING);
      Files.writeString(marker, "added\n");
      LOGGER.info("Startup class cache enabled for the next start in {}", cfg.getFileName());
      return true;
    } catch (IOException e) {
      LOGGER.info("Could not enable the startup class cache in {}", cfg, e);
      return false;
    }
  }

  /**
   * Writes the runtime's base archives when they are missing: one for compressed object pointers
   * (the default collector) and one without them (ZGC, or a heap over 32 GB). Returns true when
   * both exist afterwards.
   */
  static boolean ensureBaseArchives(Path java, Path serverDir) {
    boolean ok = true;
    for (String name : List.of(BASE_ARCHIVE, BASE_ARCHIVE_NO_COOPS)) {
      Path archive = serverDir.resolve(name);
      if (Files.isRegularFile(archive)) continue;
      if (!Files.isWritable(serverDir)) return false;
      List<String> command = new ArrayList<>();
      command.add(java.toString());
      if (name.equals(BASE_ARCHIVE_NO_COOPS)) command.add("-XX:-UseCompressedOops");
      command.add("-Xshare:dump");
      command.add("-XX:SharedArchiveFile=" + archive);
      boolean dumped = run(command) && Files.isRegularFile(archive);
      if (dumped) {
        LOGGER.info("Wrote the runtime class archive {}", archive);
      } else {
        LOGGER.info("Could not write the runtime class archive {}", archive);
      }
      ok &= dumped;
    }
    return ok;
  }

  /** Whether the config already chooses a shared archive or turns sharing off. */
  static boolean hasOptions(String cfgText) {
    return cfgText.contains("SharedArchiveFile")
        || cfgText.contains("AutoCreateSharedArchive")
        || cfgText.contains("ArchiveClassesAtExit")
        || cfgText.contains("-Xshare:off");
  }

  /** The config with the options appended to its {@code [JavaOptions]} section (made if absent). */
  static String withOptions(String cfgText) {
    return LowPauseGc.withOptions(cfgText, OPTIONS);
  }

  /**
   * The {@code -XX} options of the config's {@code [JavaOptions]}, such as the collector and the
   * heap size, which decide which base archive the runtime maps.
   */
  static List<String> jvmOptions(String cfgText) {
    List<String> options = new ArrayList<>();
    boolean inSection = false;
    for (String raw : cfgText.split("\r?\n")) {
      String line = raw.trim();
      if (line.startsWith("[")) {
        inSection = line.equalsIgnoreCase("[JavaOptions]");
        continue;
      }
      if (!inSection || !line.startsWith("java-options=")) continue;
      String option = line.substring("java-options=".length()).trim();
      if (option.startsWith("-XX:") && !option.contains("$")) options.add(option);
    }
    return options;
  }

  /** Whether {@code java} starts with the config's options plus {@link #OPTIONS}. */
  static boolean runtimeAccepts(Path java, List<String> cfgOptions, Path probeArchive) {
    List<String> command = new ArrayList<>();
    command.add(java.toString());
    command.addAll(cfgOptions);
    command.add("-XX:+AutoCreateSharedArchive");
    command.add("-XX:SharedArchiveFile=" + probeArchive);
    command.add("-version");
    return run(command);
  }

  /** {@code <runtime>\lib\server} for {@code <runtime>\bin\java.exe}, or null. */
  static Path serverDirOf(Path java) {
    Path bin = java.getParent();
    Path runtime = bin == null ? null : bin.getParent();
    if (runtime == null) return null;
    Path server = runtime.resolve("lib").resolve("server");
    return Files.isDirectory(server) ? server : null;
  }

  /** Java writes archives read-only, and Windows refuses to delete a read-only file. */
  static void deleteArchive(Path archive) throws IOException {
    if (!Files.exists(archive)) return;
    archive.toFile().setWritable(true);
    Files.deleteIfExists(archive);
  }

  private static boolean run(List<String> command) {
    try {
      Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
      p.getInputStream().transferTo(java.io.OutputStream.nullOutputStream());
      if (!p.waitFor(DUMP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
        p.destroyForcibly();
        return false;
      }
      return p.exitValue() == 0;
    } catch (IOException e) {
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }
}
