package featurecat.lizzie.proverbs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which proverbs came up in each game the player looked at, one JSON object per line; the last line
 * about a game counts.
 */
public final class ProverbBook {
  /** A proverb and how many games it came up in. */
  public record Count(Proverb proverb, int games) {}

  private static final Logger LOG = LoggerFactory.getLogger(ProverbBook.class);

  private final Path file;
  private final Map<String, Set<Proverb>> games = new LinkedHashMap<>();

  public ProverbBook(Path file) {
    this.file = file;
    if (!Files.exists(file)) return;
    try {
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        if (!line.isBlank()) read(line);
      }
    } catch (IOException e) {
      LOG.warn("The proverbs in {} could not be read", file, e);
    }
  }

  private void read(String line) {
    try {
      JSONObject json = new JSONObject(line);
      Set<Proverb> found = new LinkedHashSet<>();
      JSONArray names = json.getJSONArray("proverbs");
      for (int i = 0; i < names.length(); i++) {
        for (Proverb proverb : Proverb.values()) {
          if (proverb.name().equals(names.getString(i))) found.add(proverb);
        }
      }
      games.put(json.getString("game"), found);
    } catch (JSONException e) {
      LOG.warn("Skipped a line about proverbs that cannot be read", e);
    }
  }

  /**
   * Notes the proverbs of one player's mistakes in a game.
   *
   * @param game names the game and the player, always the same for the same two
   */
  public synchronized void note(String game, Set<Proverb> proverbs) {
    if (proverbs.equals(games.get(game))) return;
    games.put(game, Set.copyOf(proverbs));
    JSONObject line =
        new JSONObject()
            .put("at", Instant.now().toString())
            .put("game", game)
            .put("proverbs", new JSONArray(proverbs.stream().map(Proverb::name).toList()));
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Files.writeString(
          file,
          line + "\n",
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.APPEND);
    } catch (IOException e) {
      LOG.warn("The proverbs of a game could not be saved", e);
    }
  }

  /** How many games were looked at. */
  public synchronized int games() {
    return games.size();
  }

  /** The proverbs that came up, the most frequent first. */
  public synchronized List<Count> counts() {
    List<Count> counts = new ArrayList<>();
    for (Proverb proverb : Proverb.values()) {
      int found = (int) games.values().stream().filter(g -> g.contains(proverb)).count();
      if (found > 0) counts.add(new Count(proverb, found));
    }
    counts.sort(Comparator.comparingInt(c -> -c.games()));
    return counts;
  }
}
