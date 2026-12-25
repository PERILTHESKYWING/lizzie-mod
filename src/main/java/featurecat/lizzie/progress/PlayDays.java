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

/** The days the player trained in the app (Grill Me and the study tools), a date per line. */
public final class PlayDays {
  private static final Logger LOG = LoggerFactory.getLogger(PlayDays.class);
  static final String FILE = "training-days.txt";

  private final Path file;
  private final Set<LocalDate> days = new TreeSet<>();

  /** The file ends in the middle of a line: the next day must not be glued to it. */
  private boolean cutOff;

  private PlayDays(Path file) {
    this.file = file;
  }

  public static PlayDays open(Path folder) {
    PlayDays d = new PlayDays(folder.resolve(FILE));
    if (Files.isRegularFile(d.file)) {
      try {
        String all = Files.readString(d.file, StandardCharsets.UTF_8);
        d.cutOff = !all.isEmpty() && !all.endsWith("\n");
        for (String line : all.lines().toList()) {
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
          (cutOff ? "\n" : "") + day + "\n",
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.APPEND);
      cutOff = false;
    } catch (IOException e) {
      LOG.warn("Could not note the training day", e);
    }
  }
}
