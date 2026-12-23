package featurecat.lizzie.progress;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The days the player trained in the app (Grill Me, Tsumego, the AI Coach), a date per line. */
public final class PlayDays {
  private static final Logger LOG = LoggerFactory.getLogger(PlayDays.class);
  static final String FILE = "training-days.txt";

  private final Path file;
  private final Set<LocalDate> days = new TreeSet<>();

  private PlayDays(Path file) {
    this.file = file;
  }

  public static PlayDays open(Path folder) {
    PlayDays d = new PlayDays(folder.resolve(FILE));
    if (Files.isRegularFile(d.file)) {
      try {
        for (String line : Files.readAllLines(d.file, StandardCharsets.UTF_8)) {
          try {
            if (!line.isBlank()) d.days.add(LocalDate.parse(line.trim()));
          } catch (DateTimeException e) {
            // a line cut off when the app closed
          }
        }
      } catch (IOException e) {
        LOG.warn("Could not read {}", d.file, e);
      }
    }
    return d;
  }

  public synchronized Set<LocalDate> days() {
    return Set.copyOf(days);
  }

  /** Something was trained on {@code day}. */
  public synchronized void add(LocalDate day) {
    if (!days.add(day)) return;
    try {
      Files.createDirectories(file.getParent());
      Files.writeString(
          file,
          day + "\n",
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.APPEND);
    } catch (IOException e) {
      LOG.warn("Could not note the training day", e);
    }
  }
}
