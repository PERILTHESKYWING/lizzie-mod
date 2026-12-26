package featurecat.lizzie.progress;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether the opponents' own games are looked into, how deeply, and whom Fox was asked about when.
 * The window changes the first two while the search in the background writes the rest.
 */
public final class OpponentLog {
  private static final Logger LOG = LoggerFactory.getLogger(OpponentLog.class);
  static final String FILE = "opponents.json";

  /** Visits a move, unless the player asks for more: the Fast search. */
  public static final int VISITS = 64;

  private final Path file;
  private boolean on;
  private int visits = VISITS;
  private final Map<String, LocalDate> asked = new HashMap<>();

  private OpponentLog(Path file) {
    this.file = file;
  }

  /** The log kept in {@code folder}; without one nothing is looked into. */
  public static OpponentLog open(Path folder) {
    OpponentLog log = new OpponentLog(folder.resolve(FILE));
    if (!Files.isRegularFile(log.file)) return log;
    try {
      JSONObject o = new JSONObject(Files.readString(log.file, StandardCharsets.UTF_8));
      log.on = o.optBoolean("on");
      log.visits = Math.max(1, o.optInt("visits", VISITS));
      JSONObject days = o.optJSONObject("asked");
      if (days != null) {
        for (String id : days.keySet()) log.asked.put(id, LocalDate.parse(days.getString(id)));
      }
    } catch (IOException | JSONException | DateTimeException e) {
      LOG.warn("Could not read all of {}", log.file, e);
    }
    return log;
  }

  public synchronized boolean on() {
    return on;
  }

  public synchronized void on(boolean now) {
    if (on == now) return;
    on = now;
    save();
  }

  public synchronized int visits() {
    return visits;
  }

  public synchronized void visits(int now) {
    if (visits == now) return;
    visits = now;
    save();
  }

  /** The day Fox was asked about a player, or null. */
  public synchronized LocalDate asked(String id) {
    return asked.get(id);
  }

  public synchronized void ask(Collection<String> ids, LocalDate day) {
    if (ids.isEmpty()) return;
    for (String id : ids) asked.put(id, day);
    save();
  }

  private void save() {
    JSONObject days = new JSONObject();
    asked.forEach((id, day) -> days.put(id, day.toString()));
    JSONObject o = new JSONObject().put("on", on).put("visits", visits).put("asked", days);
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(FILE + ".tmp");
      Files.writeString(tmp, o.toString(), StandardCharsets.UTF_8);
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("Could not save {}", file, e);
    }
  }
}
