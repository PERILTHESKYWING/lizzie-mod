package featurecat.lizzie.progress;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The stamped seals, kept in a file: a level that later drops, or a rule that changes, never takes
 * a seal away.
 */
public final class SealBook {
  private static final Logger LOG = LoggerFactory.getLogger(SealBook.class);
  static final String FILE = "seals.json";

  /**
   * A stamped seal.
   *
   * @param day when it was earned, null when the game has no date
   * @param gameId the game, or -1
   */
  public record Stamp(Seal seal, LocalDate day, int gameId) {}

  private final Path file;
  private final Map<Seal, Stamp> stamps = new EnumMap<>(Seal.class);
  private String player = "";

  private SealBook(Path file) {
    this.file = file;
  }

  public static SealBook open(Path folder) {
    SealBook book = new SealBook(folder.resolve(FILE));
    book.load();
    return book;
  }

  private void load() {
    if (!Files.isRegularFile(file)) return;
    try {
      JSONObject o = new JSONObject(Files.readString(file, StandardCharsets.UTF_8));
      player = o.optString("player");
      JSONObject all = o.getJSONObject("seals");
      for (String name : all.keySet()) {
        JSONObject s = all.getJSONObject(name);
        Seal seal = Seal.valueOf(name);
        String day = s.optString("day");
        stamps.put(
            seal,
            new Stamp(seal, day.isEmpty() ? null : LocalDate.parse(day), s.optInt("game", -1)));
      }
    } catch (IOException
        | JSONException
        | IllegalArgumentException
        | java.time.DateTimeException e) {
      LOG.warn("Could not read the seals in {}", file, e);
    }
  }

  /**
   * Stamps what has been earned since the last time.
   *
   * @return the new stamps, in the order of {@link Seal}
   */
  List<Stamp> stamp(String me, Map<Seal, SealRules.Earned> earned) {
    if (!me.equals(player)) {
      stamps.clear();
      player = me;
    }
    List<Stamp> fresh = new ArrayList<>();
    for (SealRules.Earned e : earned.values()) {
      if (stamps.containsKey(e.seal())) continue;
      Stamp s = new Stamp(e.seal(), e.day(), e.gameId());
      stamps.put(e.seal(), s);
      fresh.add(s);
    }
    if (!fresh.isEmpty()) save();
    return fresh;
  }

  public Map<Seal, Stamp> stamps() {
    return new EnumMap<>(stamps.isEmpty() ? new EnumMap<>(Seal.class) : stamps);
  }

  private void save() {
    JSONObject all = new JSONObject();
    for (Stamp s : stamps.values()) {
      JSONObject o = new JSONObject().put("game", s.gameId());
      if (s.day() != null) o.put("day", s.day().toString());
      all.put(s.seal().name(), o);
    }
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(FILE + ".tmp");
      Files.writeString(
          tmp,
          new JSONObject().put("player", player).put("seals", all).toString(),
          StandardCharsets.UTF_8);
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("Could not save the seals", e);
    }
  }
}
