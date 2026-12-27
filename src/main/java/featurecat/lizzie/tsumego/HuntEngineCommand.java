package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tunes a KataGo analysis command for the hunt. The hunt runs several loops, each with several trap
 * checks, and screens whole batches with one-visit queries, so it wants many searches at once:
 * KataGo evaluates only {@code numAnalysisThreads} queries side by side, and a one-visit query is a
 * single network evaluation, so the usual 2 (KataGo's example config) fed the GPU batches of 2.
 * Each search keeps most of its threads, since a trap check asks one search after another and waits
 * for each (8 searches of 4 threads left XIAO's GPU 44% busy). Total threads grow at most {@link
 * #MAX_GROWTH} times the config's and stay at most {@link #MAX_THREADS}: 2x16 becomes 16x8. The
 * command is left as it is when it already sets the threads itself or its config cannot be read.
 */
public final class HuntEngineCommand {
  /** Searches the hunt wants at once. */
  static final int SEARCHES = 16;

  static final int MAX_THREADS = 128;
  static final int MAX_GROWTH = 4;

  static final String ANALYSIS_THREADS = "numAnalysisThreads";
  static final String SEARCH_THREADS = "numSearchThreads";
  static final String SEARCH_THREADS_ALIAS = "numSearchThreadsPerAnalysisThread";

  /** Reads a config file's lines. */
  public interface Reader {
    List<String> lines(Path file) throws IOException;
  }

  /** Reads a config's lines whatever its encoding: only the ASCII keys matter. */
  public static final Reader FILES = file -> Files.readAllLines(file, StandardCharsets.ISO_8859_1);

  private HuntEngineCommand() {}

  /** The command with more searches at once; the same list when it cannot tell or need not. */
  public static List<String> tuned(List<String> command, Reader reader) {
    Map<String, String> config = config(command, reader);
    if (config == null) {
      return command;
    }
    String searchKey = searchKey(config);
    int searches = number(config.get(ANALYSIS_THREADS));
    int threads = number(config.get(searchKey));
    if (searches <= 0 || threads <= 0 || searches >= SEARCHES) {
      return command;
    }
    int cap = Math.min(MAX_THREADS, MAX_GROWTH * searches * threads);
    return override(command, SEARCHES, Math.max(1, Math.min(threads, cap / SEARCHES)), searchKey);
  }

  /**
   * The command for searching many independent positions (every turn of many games): as many
   * threads in all as {@link #tuned} allows, each its own search. A search shared by several
   * threads spends some visits on lines the others already took; with plenty of positions waiting,
   * one thread per search gives more visits per second and the same quality. The same list when it
   * cannot tell or need not.
   */
  public static List<String> oneThreadPerSearch(List<String> command, Reader reader) {
    Map<String, String> config = config(command, reader);
    if (config == null) {
      return command;
    }
    String searchKey = searchKey(config);
    int searches = number(config.get(ANALYSIS_THREADS));
    int threads = number(config.get(searchKey));
    if (searches <= 0 || threads <= 0) {
      return command;
    }
    int total = Math.min(MAX_THREADS, MAX_GROWTH * searches * threads);
    if (threads == 1 && searches >= total) {
      return command;
    }
    return override(command, total, 1, searchKey);
  }

  /**
   * The command for somebody who looks at one position and now and then at a whole game: every
   * search keeps the threads its config gives it, and up to {@code most} run at once, as far as
   * {@link #tuned}'s limits allow. On an RTX 5070 Ti one position is searched 1.45 times as fast
   * with 16 threads as with 8, and many at once hardly slower. The same list when it cannot tell.
   */
  public static List<String> atOnce(List<String> command, int most, Reader reader) {
    Map<String, String> config = config(command, reader);
    if (config == null) {
      return command;
    }
    String searchKey = searchKey(config);
    int searches = number(config.get(ANALYSIS_THREADS));
    int threads = number(config.get(searchKey));
    if (searches <= 0 || threads <= 0) {
      return command;
    }
    int cap = Math.min(MAX_THREADS, MAX_GROWTH * searches * threads);
    int wanted = Math.max(searches, Math.min(most, cap / threads));
    return override(command, wanted, threads, searchKey);
  }

  /** The command with exactly these threads (for measuring); the same list when it cannot. */
  public static List<String> withThreads(
      List<String> command, int searches, int threads, Reader reader) {
    Map<String, String> config = config(command, reader);
    return config == null ? command : override(command, searches, threads, searchKey(config));
  }

  /** The config's keys, or null when the command sets the threads itself or has no config. */
  private static Map<String, String> config(List<String> command, Reader reader) {
    if (command.contains("-analysis-threads") || command.contains("--analysis-threads")) {
      return null;
    }
    int configAt = indexOf(command, "-config");
    if (configAt < 0 || configAt + 1 >= command.size()) {
      return null;
    }
    Map<String, String> overrides = keys(List.of(override(command).split(",")));
    if (overrides.containsKey(ANALYSIS_THREADS)
        || overrides.containsKey(SEARCH_THREADS)
        || overrides.containsKey(SEARCH_THREADS_ALIAS)) {
      return null;
    }
    try {
      return keys(reader.lines(Paths.get(command.get(configAt + 1))));
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  /** The key the config uses for threads per search: KataGo refuses both spellings at once. */
  private static String searchKey(Map<String, String> config) {
    return config.containsKey(SEARCH_THREADS_ALIAS) ? SEARCH_THREADS_ALIAS : SEARCH_THREADS;
  }

  private static String override(List<String> command) {
    int at = indexOf(command, "-override-config");
    return at >= 0 && at + 1 < command.size() ? command.get(at + 1) : "";
  }

  private static List<String> override(
      List<String> command, int searches, int threads, String searchKey) {
    String ours = ANALYSIS_THREADS + "=" + searches + "," + searchKey + "=" + threads;
    List<String> out = new ArrayList<>(command);
    int at = indexOf(command, "-override-config");
    if (at >= 0 && at + 1 < command.size()) {
      String old = command.get(at + 1);
      out.set(at + 1, old.trim().isEmpty() ? ours : old + "," + ours);
    } else {
      out.add("-override-config");
      out.add(ours);
    }
    return out;
  }

  private static int indexOf(List<String> command, String option) {
    for (int i = 0; i < command.size(); i++) {
      String c = command.get(i);
      if (c.equals(option) || c.equals("-" + option)) {
        return i;
      }
    }
    return -1;
  }

  /** {@code key = value} lines (or comma-separated pairs), comments after {@code #} ignored. */
  static Map<String, String> keys(List<String> lines) {
    Map<String, String> out = new HashMap<>();
    for (String line : lines) {
      int hash = line.indexOf('#');
      String text = hash >= 0 ? line.substring(0, hash) : line;
      int eq = text.indexOf('=');
      if (eq > 0) {
        out.put(text.substring(0, eq).trim(), text.substring(eq + 1).trim());
      }
    }
    return out;
  }

  private static int number(String value) {
    try {
      return value == null ? -1 : Integer.parseInt(value.trim());
    } catch (NumberFormatException e) {
      return -1;
    }
  }
}
