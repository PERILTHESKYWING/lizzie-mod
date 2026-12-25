package featurecat.lizzie.phoneapp;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.json.JSONObject;

/**
 * The files the tools keep, such as the answers of the drills. A page has them in its memory only,
 * so the page takes them out to hold on to them, and brings them back the next time.
 */
final class Shelf {
  /** Unfinished files and films, which are only there to be handed over. */
  private static final String PASSING = ".*\\.(new|part|gif)";

  private Shelf() {}

  /** What there is under {@code folder}, each with a mark that changes when the file does. */
  static String list(String folder) {
    JSONObject files = new JSONObject();
    walk(new File(folder), files);
    return files.toString();
  }

  private static void walk(File folder, JSONObject files) {
    File[] inside = folder.listFiles();
    if (inside == null) return;
    for (File file : inside) {
      if (file.isDirectory()) walk(file, files);
      else if (!file.getName().matches(PASSING)) {
        files.put(file.getPath(), file.length() + ":" + file.lastModified());
      }
    }
  }

  static String read(String file) {
    try {
      return Packed.read(Path.of(file));
    } catch (IOException e) {
      return null;
    }
  }

  static void write(String file, String text) {
    try {
      Path path = Path.of(file);
      Files.createDirectories(path.getParent());
      Files.write(path, text.getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
