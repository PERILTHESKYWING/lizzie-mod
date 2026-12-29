package featurecat.lizzie.update;

import featurecat.lizzie.util.OsPlatform;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Starts this Lizzie a second time, without a window, for work that goes on while it is closed. It
 * is the app's own launcher that starts, as Windows' firewall knows it already and asks nothing;
 * another program would bring up its question. The launcher takes the options of the app's config
 * with it, which are made for a window: a smaller Java comes in through the environment.
 */
public final class BackgroundLizzie {
  /** Set in the environment of a process that has the options below. */
  static final String SMALL = "LIZZIE_BACKGROUND";

  /** Has it everywhere, for trying it out without the packaged app. */
  private static final String TRY = "lizzie.background";

  /**
   * One collector that keeps little, less memory, and no part in {@link StartupClassCache}: the
   * first process to end after an update writes that cache, and these few classes would be of no
   * use to the window.
   */
  static final String OPTIONS =
      "-XX:-UseZGC -XX:-UseG1GC -XX:-UseParallelGC -XX:+UseSerialGC -Xms16m -Xmx2g"
          + " -XX:-AutoCreateSharedArchive -Djava.awt.headless=true";

  private static final String JAVA_OPTIONS = "_JAVA_OPTIONS";

  private final List<String> program;
  private final String argument;
  private final Path work;

  BackgroundLizzie(List<String> program, String argument, Path work) {
    this.program = program;
    this.argument = argument;
    this.work = work;
  }

  /**
   * @param argument tells the app what it is started for; the working directory comes after it
   * @return null where there is no such program: outside the packaged app for Windows
   */
  public static BackgroundLizzie of(String argument, Path work) {
    String launcher = launcher();
    if (launcher != null) return new BackgroundLizzie(List.of(launcher), argument, work);
    if (!Boolean.getBoolean(TRY)) return null;
    String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    String classes = System.getProperty("java.class.path");
    return new BackgroundLizzie(
        List.of(java, "-D" + TRY + "=true", "-cp", classes, "featurecat.lizzie.Lizzie"),
        argument,
        work);
  }

  /** The program the user starts, or null outside the packaged app for Windows. */
  static String launcher() {
    String launcher = OsPlatform.isWindows() ? System.getProperty("jpackage.app-path") : null;
    return launcher != null && Files.isRegularFile(Path.of(launcher)) ? launcher : null;
  }

  /** Whether this process is a small one. */
  public static boolean isSmall() {
    return System.getenv(SMALL) != null;
  }

  /** What Windows is to run. It cannot give the options along, so what it starts starts this. */
  public String command() {
    List<String> words = new ArrayList<>(program);
    words.add(argument);
    words.add(work.toString());
    StringBuilder line = new StringBuilder();
    for (String word : words) {
      if (!line.isEmpty()) line.append(' ');
      line.append(word.startsWith("--") ? word : '"' + word + '"');
    }
    return line.toString();
  }

  /**
   * Starts it. It goes on when this process ends.
   *
   * @param more further arguments
   */
  public Process start(String... more) throws IOException {
    List<String> words = new ArrayList<>(program);
    words.add(argument);
    words.add(work.toString());
    words.addAll(List.of(more));
    ProcessBuilder builder = new ProcessBuilder(words);
    Path home = Path.of(program.get(0)).getParent();
    if (program.size() == 1 && home != null) builder.directory(home.toFile());
    small(builder.environment());
    builder.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
    builder.redirectInput(nothing());
    return builder.start();
  }

  static void small(Map<String, String> environment) {
    if (environment.put(SMALL, "1") != null) return;
    String own = environment.get(JAVA_OPTIONS);
    environment.put(JAVA_OPTIONS, own == null || own.isBlank() ? OPTIONS : own + " " + OPTIONS);
  }

  /** The other process must not hang on to a pipe of this one. */
  private static ProcessBuilder.Redirect nothing() {
    return ProcessBuilder.Redirect.from(new File(OsPlatform.isWindows() ? "NUL" : "/dev/null"));
  }
}
