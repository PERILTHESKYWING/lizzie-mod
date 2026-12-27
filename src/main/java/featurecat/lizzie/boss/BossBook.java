package featurecat.lizzie.boss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the mountain remembers between two visits besides the answers: the fights that wait for the
 * player where they were left, the starts that were used, and the films that were seen.
 */
public final class BossBook {
  private static final Logger LOG = LoggerFactory.getLogger(BossBook.class);

  /** So many starts are remembered before the oldest may come again. */
  private static final int USED = 400;

  private final Path file;
  private final JSONObject waiting;
  private final List<String> used = new ArrayList<>();
  private final List<String> seen = new ArrayList<>();

  /**
   * @param file where it is kept, or null to keep nothing
   */
  public BossBook(Path file) {
    this.file = file;
    JSONObject read = read(file);
    JSONObject fights = read.optJSONObject("waiting");
    waiting = fights == null ? new JSONObject() : fights;
    fill(used, read.optJSONArray("used"));
    fill(seen, read.optJSONArray("seen"));
  }

  private static JSONObject read(Path file) {
    if (file == null || !Files.exists(file)) return new JSONObject();
    try {
      return new JSONObject(Files.readString(file));
    } catch (IOException | JSONException e) {
      LOG.warn("The boss fights that were left could not be read", e);
      return new JSONObject();
    }
  }

  private static void fill(List<String> list, JSONArray from) {
    for (int i = 0; from != null && i < from.length(); i++) list.add(from.getString(i));
  }

  /** The fight with this boss that waits, as {@link BoardFight#json} wrote it, or null. */
  public JSONObject waiting(Boss boss) {
    return waiting.optJSONObject(boss.id());
  }

  /** Keeps a fight for another day, in the place of the one that was there. */
  public void keep(Boss boss, JSONObject fight) {
    waiting.put(boss.id(), fight);
    save();
  }

  /** The fight is over, and its start is not used again soon. */
  public void over(Boss boss, String start) {
    waiting.remove(boss.id());
    used.remove(start);
    used.add(start);
    while (used.size() > USED) used.remove(0);
    save();
  }

  /** The starts that were played, the oldest first. */
  public List<String> used() {
    return List.copyOf(used);
  }

  /** Whether something, such as a film, was shown before; from now on it was. */
  public boolean see(String what) {
    if (seen.contains(what)) return true;
    seen.add(what);
    save();
    return false;
  }

  private void save() {
    if (file == null) return;
    JSONObject json =
        new JSONObject()
            .put("waiting", waiting)
            .put("used", new JSONArray(used))
            .put("seen", new JSONArray(seen));
    try {
      Files.createDirectories(file.getParent());
      Files.write(file, json.toString().getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      LOG.warn("The boss fights could not be kept", e);
    }
  }
}
