package featurecat.lizzie.explorer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The accounts Fox links to each other ({@link FoxPlayerLookup#linkedAccount}: a professional's
 * real-name and online accounts), as Fox imports find them, kept in the explorer's folder in the
 * "name = other accounts" form of {@link FoxNicknames}, so the player ratings know both accounts
 * are one player.
 */
public final class FoxLinks {
  private static final Logger LOG = LoggerFactory.getLogger(FoxLinks.class);
  static final String FILE = "fox-links.txt";

  private FoxLinks() {}

  /** Notes that {@code linked} are {@code account}'s other accounts; known links are skipped. */
  public static synchronized void remember(Path folder, String account, List<String> linked) {
    if (folder == null || account == null || account.isBlank() || linked.isEmpty()) return;
    Map<String, List<String>> known = FoxNicknames.parse(read(folder));
    StringBuilder lines = new StringBuilder();
    for (String other : linked) {
      if (other.isBlank() || other.equals(account) || links(known, account, other)) continue;
      lines.append(account.trim()).append(" = ").append(other.trim()).append('\n');
    }
    if (lines.length() == 0) return;
    try {
      Files.createDirectories(folder);
      Files.writeString(
          folder.resolve(FILE),
          lines,
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.APPEND);
    } catch (IOException e) {
      LOG.warn("Could not note Fox's linked accounts in {}", folder, e);
    }
  }

  private static boolean links(Map<String, List<String>> known, String a, String b) {
    return known.getOrDefault(a, List.of()).contains(b)
        || known.getOrDefault(b, List.of()).contains(a);
  }

  /** The links noted so far, one per line; "" when none. */
  public static String read(Path folder) {
    Path file = folder == null ? null : folder.resolve(FILE);
    try {
      return file != null && Files.isRegularFile(file)
          ? Files.readString(file, StandardCharsets.UTF_8)
          : "";
    } catch (IOException e) {
      LOG.warn("Could not read Fox's linked accounts from {}", file, e);
      return "";
    }
  }
}
