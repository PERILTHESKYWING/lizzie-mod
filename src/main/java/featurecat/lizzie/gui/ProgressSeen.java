package featurecat.lizzie.gui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Who the player is, and what they saw last time: the window only moves what has changed since.
 * Kept beside the leagues.
 */
final class ProgressSeen {
  private static final Logger LOG = LoggerFactory.getLogger(ProgressSeen.class);
  static final String FILE = "player.json";

  private final Path file;
  private JSONObject values = new JSONObject();

  private ProgressSeen(Path file) {
    this.file = file;
  }

  static ProgressSeen open(Path folder) {
    ProgressSeen seen = new ProgressSeen(folder.resolve(FILE));
    if (Files.isRegularFile(seen.file)) {
      try {
        seen.values = new JSONObject(Files.readString(seen.file, StandardCharsets.UTF_8));
      } catch (IOException | JSONException e) {
        LOG.warn("Ignoring unreadable {}", seen.file, e);
      }
    }
    return seen;
  }

  /** A record that is never saved, for tests and pictures. */
  static ProgressSeen nowhere() {
    return new ProgressSeen(null);
  }

  /** The player's name as they picked it, "" before they did. */
  String player() {
    return values.optString("player");
  }

  /** Another player starts with nothing seen. */
  void player(String name) {
    values = new JSONObject().put("player", name);
    save();
  }

  double number(String key, double otherwise) {
    return values.optDouble(key, otherwise);
  }

  String text(String key) {
    return values.optString(key);
  }

  void put(String key, double value) {
    if (number(key, Double.NaN) == value) return;
    values.put(key, value);
    save();
  }

  void put(String key, String value) {
    if (text(key).equals(value)) return;
    values.put(key, value);
    save();
  }

  private void save() {
    if (file == null) return;
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(FILE + ".tmp");
      Files.writeString(tmp, values.toString(1), StandardCharsets.UTF_8);
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("Could not save {}", file, e);
    }
  }
}
