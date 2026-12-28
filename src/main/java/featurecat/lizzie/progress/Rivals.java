package featurecat.lizzie.progress;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The players the user hung on the wall themself, a name per line. */
public final class Rivals {
  private static final Logger LOG = LoggerFactory.getLogger(Rivals.class);
  static final String FILE = "rivals.txt";

  private final Path file;
  private final Set<String> names = new LinkedHashSet<>();

  private Rivals(Path file) {
    this.file = file;
  }

  public static Rivals open(Path folder) {
    Rivals r = new Rivals(folder.resolve(FILE));
    if (!Files.isRegularFile(r.file)) return r;
    try {
      // a name may have a comma of its own
      for (String name : Files.readString(r.file, StandardCharsets.UTF_8).split("[\\r\\n]+")) {
        if (!name.isBlank()) r.names.add(name.strip());
      }
    } catch (IOException e) {
      LOG.warn("Could not read {}", r.file, e);
    }
    return r;
  }

  /** The names in a text: one a line, or with commas between them. */
  public static List<String> names(String text) {
    Set<String> names = new LinkedHashSet<>();
    for (String name : text.split("[\\r\\n,，、;；\\t]+")) {
      if (!name.isBlank()) names.add(name.strip());
    }
    return new ArrayList<>(names);
  }

  public List<String> names() {
    return List.copyOf(names);
  }

  public void add(Collection<String> more) {
    if (names.addAll(more)) save();
  }

  public void remove(Collection<String> gone) {
    if (names.removeAll(gone)) save();
  }

  private void save() {
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(FILE + ".tmp");
      Files.writeString(tmp, String.join("\n", names) + "\n", StandardCharsets.UTF_8);
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("Could not save {}", file, e);
    }
  }
}
