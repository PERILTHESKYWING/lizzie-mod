package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tunes a KataGo analysis command for the hunt. The hunt checks several traps side by side, and
 * each asks short searches of a few hundred visits, so it wants many searches at once with few
 * threads each. Analysis configs usually run 2 searches of 16 threads (KataGo's example config):
 * the same threads as 8 searches of 4 keep the GPU's batches as big, no hunt query waits behind two
 * others, and a short search wastes fewer visits on threads that explore the same lines. The
 * command is left as it is when it already sets the threads itself or its config cannot be read.
 */
public final class HuntEngineCommand {
  /** Searches the hunt wants at once: a little more than {@code Settings.standard().parallel}. */
  static final int MAX_SEARCHES = 8;

  static final String ANALYSIS_THREADS = "numAnalysisThreads";
  static final String SEARCH_THREADS = "numSearchThreads";
  static final String SEARCH_THREADS_ALIAS = "numSearchThreadsPerAnalysisThread";

  /** Reads a config file's lines. */
  public interface Reader {
    List<String> lines(Path file) throws IOException;
  }

  private HuntEngineCommand() {}

  /** The command with more, thinner searches; the same list when it cannot tell or need not. */
  public static List<String> tuned(List<String> command, Reader reader) {
    if (command.contains("-analysis-threads") || command.contains("--analysis-threads")) {
      return command;
    }
    int configAt = indexOf(command, "-config");
    if (configAt < 0 || configAt + 1 >= command.size()) {
      return command;
    }
    int overrideAt = indexOf(command, "-override-config");
    String override =
        overrideAt >= 0 && overrideAt + 1 < command.size() ? command.get(overrideAt + 1) : "";
    Map<String, String> overrides = keys(List.of(override.split(",")));
    if (overrides.containsKey(ANALYSIS_THREADS)
        || overrides.containsKey(SEARCH_THREADS)
        || overrides.containsKey(SEARCH_THREADS_ALIAS)) {
      return command;
    }
    Map<String, String> config;
    try {
      config = keys(reader.lines(Paths.get(command.get(configAt + 1))));
    } catch (IOException | RuntimeException e) {
      return command;
    }
    int searches = number(config.get(ANALYSIS_THREADS));
    // Override the key the config uses: KataGo refuses both spellings at once.
    String searchKey =
        config.containsKey(SEARCH_THREADS_ALIAS) ? SEARCH_THREADS_ALIAS : SEARCH_THREADS;
    int threads = number(config.get(searchKey));
    if (searches <= 0 || threads <= 0) {
      return command;
    }
    int total = searches * threads;
    int wanted = Math.min(MAX_SEARCHES, total);
    if (wanted <= searches) {
      return command;
    }
    String ours =
        ANALYSIS_THREADS + "=" + wanted + "," + searchKey + "=" + Math.max(1, total / wanted);
    List<String> out = new ArrayList<>(command);
    if (overrideAt >= 0 && overrideAt + 1 < command.size()) {
      out.set(overrideAt + 1, override.trim().isEmpty() ? ours : override + "," + ours);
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
