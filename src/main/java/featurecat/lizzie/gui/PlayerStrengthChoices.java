package featurecat.lizzie.gui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the player strength window was last set to: its kifu collections (empty: all), search depth
 * and order of players, kept in the library folder. A missing or damaged file gives the defaults.
 */
record PlayerStrengthChoices(Set<Integer> collections, int depth, int sort) {
  private static final Logger LOG = LoggerFactory.getLogger(PlayerStrengthChoices.class);
  static final String FILE = "player-strength.json";
  static final PlayerStrengthChoices DEFAULT = new PlayerStrengthChoices(Set.of(), 1, 0);

  PlayerStrengthChoices {
    collections = Set.copyOf(collections);
  }

  PlayerStrengthChoices withCollections(Set<Integer> ids) {
    return new PlayerStrengthChoices(ids, depth, sort);
  }

  PlayerStrengthChoices withDepth(int index) {
    return new PlayerStrengthChoices(collections, index, sort);
  }

  PlayerStrengthChoices withSort(int index) {
    return new PlayerStrengthChoices(collections, depth, index);
  }

  static PlayerStrengthChoices load(Path folder) {
    Path file = folder.resolve(FILE);
    if (!Files.isRegularFile(file)) return DEFAULT;
    try {
      JSONObject o = new JSONObject(Files.readString(file, StandardCharsets.UTF_8));
      Set<Integer> ids = new LinkedHashSet<>();
      JSONArray a = o.optJSONArray("collections");
      if (a != null) for (int i = 0; i < a.length(); i++) ids.add(a.getInt(i));
      return new PlayerStrengthChoices(
          ids, clamp(o.optInt("depth", 1), 2), clamp(o.optInt("sort", 0), 2));
    } catch (IOException | RuntimeException e) {
      LOG.warn("Ignoring unreadable player strength choices {}", file, e);
      return DEFAULT;
    }
  }

  void save(Path folder) {
    JSONObject o = new JSONObject();
    o.put("collections", new JSONArray(collections.stream().sorted().toList()));
    o.put("depth", depth);
    o.put("sort", sort);
    try {
      Files.createDirectories(folder);
      Path tmp = folder.resolve(FILE + ".tmp");
      Files.writeString(tmp, o.toString(2), StandardCharsets.UTF_8);
      Files.move(tmp, folder.resolve(FILE), StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("Could not save player strength choices", e);
    }
  }

  private static int clamp(int v, int max) {
    return Math.max(0, Math.min(max, v));
  }
}
