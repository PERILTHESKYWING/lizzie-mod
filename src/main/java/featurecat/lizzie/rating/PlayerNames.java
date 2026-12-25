package featurecat.lizzie.rating;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The user's own list of who is who, a text file in the library's folder: a person per line, the
 * name to show = other names, with commas between them. See {@link PlayerDirectory}.
 */
public final class PlayerNames {
  private static final Logger LOG = LoggerFactory.getLogger(PlayerNames.class);
  static final String FILE = "player-names.txt";

  private PlayerNames() {}

  /** The list as it is written, "" when there is none. */
  public static String read(Path folder) {
    Path file = folder.resolve(FILE);
    if (!Files.isRegularFile(file)) return "";
    try {
      return Files.readString(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      LOG.warn("Could not read {}", file, e);
      return "";
    }
  }

  public static void write(Path folder, String names) throws IOException {
    Files.createDirectories(folder);
    Path tmp = folder.resolve(FILE + ".tmp");
    String text = names.isEmpty() || names.endsWith("\n") ? names : names + "\n";
    Files.writeString(tmp, text, StandardCharsets.UTF_8);
    Files.move(tmp, folder.resolve(FILE), StandardCopyOption.REPLACE_EXISTING);
  }

  /** Makes several names one person, shown under the first of them. */
  public static void join(Path folder, List<String> names) throws IOException {
    if (names.size() < 2) return;
    String before = read(folder);
    if (!before.isEmpty() && !before.endsWith("\n")) before += "\n";
    write(
        folder, before + names.get(0) + " = " + String.join(", ", names.subList(1, names.size())));
  }
}
