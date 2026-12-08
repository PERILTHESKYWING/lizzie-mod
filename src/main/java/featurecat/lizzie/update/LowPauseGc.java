package featurecat.lizzie.update;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Switches the Windows app to Java's generational ZGC, whose pauses stay under a millisecond. The
 * default collector paused the program for several to tens of milliseconds now and then, which
 * shows as a dropped frame while the board redraws.
 *
 * <p>The options go into the launcher config ({@code app\\<App>.cfg}) and apply from the next
 * start. They are added only after the bundled runtime started with them ({@code java -version}),
 * and only once: a marker next to the config remembers it, so options removed by hand stay removed.
 * The {@code .bak} copy used to restore the previous version is not touched.
 */
public final class LowPauseGc {
  private static final Logger LOGGER = LoggerFactory.getLogger(LowPauseGc.class);
  static final List<String> OPTIONS = List.of("-XX:+UseZGC", "-XX:+ZGenerational");
  static final String MARKER_SUFFIX = ".low-pause-gc";

  /** Any collector choice such as {@code -XX:+UseParallelGC} or {@code -XX:+UseShenandoahGC}. */
  private static final Pattern COLLECTOR_CHOICE = Pattern.compile("Use\\w*GC\\b");

  private LowPauseGc() {}

  /**
   * On the Windows app image, adds the options in the background when not done before, then the
   * {@link StartupClassCache} (in the same thread: both rewrite the launcher config).
   */
  public static void ensureInBackground() {
    if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) return;
    Thread t =
        new Thread(
            () -> {
              Path jar = runningJar();
              if (jar == null) return;
              Path java = javaNextTo(jar);
              try {
                ensure(jar, java);
              } catch (RuntimeException e) {
                LOGGER.info("Low-pause GC setup skipped", e);
              }
              try {
                StartupClassCache.ensure(jar, java);
              } catch (RuntimeException e) {
                LOGGER.info("Startup class cache setup skipped", e);
              }
            },
            "launcher-options");
    t.setDaemon(true);
    t.setPriority(Thread.MIN_PRIORITY);
    t.start();
  }

  /**
   * Adds the options to the launcher config naming {@code jar} when {@code java} starts with them.
   * Returns true when the config was changed.
   */
  static boolean ensure(Path jar, Path java) {
    Path cfg = launcherConfig(jar);
    if (cfg == null) return false;
    Path marker = cfg.resolveSibling(cfg.getFileName() + MARKER_SUFFIX);
    if (Files.exists(marker)) return false;
    try {
      String text = Files.readString(cfg, StandardCharsets.ISO_8859_1);
      if (hasOptions(text)) {
        Files.writeString(marker, "present\n");
        return false;
      }
      if (java == null || !runtimeAccepts(java)) return false;
      String updated = withOptions(text);
      Path tmp = cfg.resolveSibling(cfg.getFileName() + ".gc.tmp");
      Files.write(tmp, updated.getBytes(StandardCharsets.ISO_8859_1));
      Files.move(tmp, cfg, StandardCopyOption.REPLACE_EXISTING);
      Files.writeString(marker, "added\n");
      LOGGER.info("Low-pause GC enabled for the next start in {}", cfg.getFileName());
      return true;
    } catch (IOException e) {
      LOGGER.info("Could not enable low-pause GC in {}", cfg, e);
      return false;
    }
  }

  /**
   * Whether a collector is already chosen. ZGC next to another collector stops the JVM from
   * starting ("Multiple garbage collectors selected"), so any choice made by hand is left alone.
   */
  static boolean hasOptions(String cfgText) {
    return COLLECTOR_CHOICE.matcher(cfgText).find() || cfgText.contains("GC=");
  }

  /** The config with the options appended to its {@code [JavaOptions]} section (made if absent). */
  static String withOptions(String cfgText) {
    return withOptions(cfgText, OPTIONS);
  }

  /** The config with {@code options} appended to its {@code [JavaOptions]} section. */
  static String withOptions(String cfgText, List<String> options) {
    String nl = cfgText.contains("\r\n") ? "\r\n" : "\n";
    List<String> lines = new ArrayList<>(List.of(cfgText.split("\r?\n", -1)));
    if (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) lines.remove(lines.size() - 1);
    int section = -1;
    for (int i = 0; i < lines.size(); i++) {
      if (lines.get(i).trim().equalsIgnoreCase("[JavaOptions]")) section = i;
    }
    List<String> add = new ArrayList<>();
    for (String option : options) add.add("java-options=" + option);
    if (section < 0) {
      lines.add("[JavaOptions]");
      lines.addAll(add);
    } else {
      int end = section + 1;
      while (end < lines.size() && !lines.get(end).trim().startsWith("[")) end++;
      while (end > section + 1 && lines.get(end - 1).trim().isEmpty()) end--;
      lines.addAll(end, add);
    }
    return String.join(nl, lines) + nl;
  }

  /** Whether {@code java} starts with the options (a quick {@code -version} run). */
  static boolean runtimeAccepts(Path javaExe) {
    if (!Files.isRegularFile(javaExe)) return false;
    List<String> command = new ArrayList<>();
    command.add(javaExe.toString());
    command.addAll(OPTIONS);
    command.add("-version");
    try {
      Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
      p.getInputStream().transferTo(java.io.OutputStream.nullOutputStream());
      if (!p.waitFor(30, TimeUnit.SECONDS)) {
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

  /** The launcher config next to {@code jar} that names it, or null. */
  static Path launcherConfig(Path jar) {
    Path dir = jar.getParent();
    if (dir == null) return null;
    String name = jar.getFileName().toString();
    try (Stream<Path> files = Files.list(dir)) {
      return files
          .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".cfg"))
          .filter(
              p -> {
                try {
                  return Files.readString(p, StandardCharsets.ISO_8859_1).contains(name);
                } catch (IOException e) {
                  return false;
                }
              })
          .findFirst()
          .orElse(null);
    } catch (IOException e) {
      return null;
    }
  }

  /** The bundled runtime of a jpackage app image: {@code <app>\\..\\runtime\\bin\\java.exe}. */
  static Path javaNextTo(Path jar) {
    Path app = jar.getParent();
    Path root = app == null ? null : app.getParent();
    if (root == null) return null;
    Path java = root.resolve("runtime").resolve("bin").resolve("java.exe");
    return Files.isRegularFile(java) ? java : null;
  }

  private static Path runningJar() {
    try {
      Path p =
          Path.of(LowPauseGc.class.getProtectionDomain().getCodeSource().getLocation().toURI());
      return Files.isRegularFile(p) && p.toString().endsWith(".jar") ? p : null;
    } catch (Exception e) {
      return null;
    }
  }
}
