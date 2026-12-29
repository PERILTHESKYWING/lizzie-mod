package featurecat.lizzie.rating;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
    try {
      return written(folder);
    } catch (IOException e) {
      LOG.warn("Could not read {}", folder.resolve(FILE), e);
      return "";
    }
  }

  /**
   * The list as an editor may have left it: Notepad saves in the system's charset or with a mark.
   */
  private static String written(Path folder) throws IOException {
    Path file = folder.resolve(FILE);
    if (!Files.isRegularFile(file)) return "";
    byte[] bytes = Files.readAllBytes(file);
    String text;
    try {
      text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
    } catch (CharacterCodingException e) {
      text = new String(bytes, Charset.forName("GB18030"));
    }
    return text.startsWith("\uFEFF") ? text.substring(1) : text;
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
    String before = written(folder);
    if (!before.isEmpty() && !before.endsWith("\n")) before += "\n";
    write(folder, before + line(names));
  }

  private static String line(List<String> names) {
    List<String> all = names.stream().map(PlayerDirectory::written).toList();
    return all.get(0) + " = " + String.join(", ", all.subList(1, all.size()));
  }

  /** Whether a list says that a name is somebody's who has others, too. */
  public static boolean joins(String names, String name) {
    return !without(names, name).equals(names);
  }

  /** Takes a name out of the list: whoever it was put to is somebody else again. */
  public static void leave(Path folder, String name) throws IOException {
    String before = written(folder);
    String after = without(before, name);
    if (!after.equals(before)) write(folder, after);
  }

  /** The list without a name; the lines it is not in stay as they were written. */
  private static String without(String names, String name) {
    String key = PlayerDirectory.key(name);
    if (key.isEmpty()) return names;
    StringBuilder text = new StringBuilder();
    for (String line : names.split("(?<=\n)")) {
      Map<String, List<String>> parsed = PlayerDirectory.parse(line);
      if (parsed.isEmpty()) {
        text.append(line);
        continue;
      }
      Map.Entry<String, List<String>> person = parsed.entrySet().iterator().next();
      List<String> all = new ArrayList<>(List.of(person.getKey()));
      all.addAll(person.getValue());
      if (!all.removeIf(n -> PlayerDirectory.key(n).equals(key))) text.append(line);
      else if (all.size() > 1) {
        text.append(line(all)).append('\n');
      }
    }
    return text.toString();
  }
}
