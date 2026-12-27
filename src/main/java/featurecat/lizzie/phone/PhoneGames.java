package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The games of the phone as SGF files in a folder of this computer. A game keeps its file while it
 * goes on; deleting it on the phone leaves the file here.
 */
public final class PhoneGames implements AutoCloseable {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);
  private static final Pattern ID = Pattern.compile("[a-z0-9]{4,24}");
  private static final Pattern DAY = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
  private static final int LONGEST_TITLE = 80;

  private final Path folder;
  private final ExecutorService writer =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread thread = new Thread(r, "phone-games");
            thread.setDaemon(true);
            return thread;
          });

  public PhoneGames(Path folder) {
    this.folder = folder;
  }

  public Path folder() {
    return folder;
  }

  /**
   * Writes a game down: {@code game} is the phone's name for it, {@code day}, {@code title} and
   * {@code sgf} say the rest. {@code done} hears null, or what went wrong.
   */
  void save(JSONObject question, Consumer<String> done) {
    String id = question.getString("game");
    String sgf = question.getString("sgf");
    if (!ID.matcher(id).matches()) throw new IllegalArgumentException("game");
    if (!sgf.stripLeading().startsWith("(")) throw new IllegalArgumentException("sgf");
    String name = fileName(id, question.optString("day"), question.optString("title"));
    writer.execute(
        () -> {
          String problem = null;
          try {
            write(id, name, sgf);
          } catch (IOException | RuntimeException e) {
            LOG.warn("A game of the phone was not saved", e);
            problem = String.valueOf(e.getMessage());
          }
          done.accept(problem);
        });
  }

  /** A name Windows, macOS and Linux all take; the id at its end finds the file again. */
  static String fileName(String id, String day, String title) {
    String words = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").strip();
    if (words.codePointCount(0, words.length()) > LONGEST_TITLE) {
      words = words.substring(0, words.offsetByCodePoints(0, LONGEST_TITLE)).strip();
    }
    String date = DAY.matcher(day).matches() ? day + " " : "";
    return date + (words.isEmpty() ? "" : words + " ") + ending(id);
  }

  private static String ending(String id) {
    return "(" + id + ").sgf";
  }

  private void write(String id, String name, String sgf) throws IOException {
    Files.createDirectories(folder);
    Path file = place(name);
    Path fresh = folder.resolve(id + ".part");
    Files.write(fresh, sgf.getBytes(StandardCharsets.UTF_8));
    Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
    // the players' names may have changed since the last time
    try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
      for (Path other : files) {
        String known = other.getFileName().toString();
        if (known.endsWith(ending(id)) && !other.equals(file)) Files.delete(other);
      }
    }
  }

  /** Some systems are set to a language whose letters the name does not fit into. */
  private Path place(String name) {
    try {
      return folder.resolve(name);
    } catch (InvalidPathException e) {
      return folder.resolve(name.replaceAll("[^ -~]+", "_"));
    }
  }

  @Override
  public void close() {
    writer.shutdown();
  }
}
