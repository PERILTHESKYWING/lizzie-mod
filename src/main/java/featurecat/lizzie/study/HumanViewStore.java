package featurecat.lizzie.study;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Remembers what each rank plays in positions already asked about, so a game opened again is
 * labelled at once. One line per position and rank; the oldest go when there are too many.
 */
final class HumanViewStore {
  private static final Logger LOG = LoggerFactory.getLogger(HumanViewStore.class);
  static final int MOST = 30_000;

  private final Path file;
  private final int most;
  private final Map<String, HumanView> views;
  private boolean loaded;

  HumanViewStore(Path file) {
    this(file, MOST);
  }

  HumanViewStore(Path file, int most) {
    this.file = file;
    this.most = most;
    this.views =
        new LinkedHashMap<>() {
          @Override
          protected boolean removeEldestEntry(Map.Entry<String, HumanView> eldest) {
            return size() > most;
          }
        };
  }

  synchronized HumanView get(String key) {
    load();
    return views.get(key);
  }

  synchronized void put(String key, HumanView view) {
    load();
    if (views.put(key, view) != null || file == null) return;
    try (Writer out =
        Files.newBufferedWriter(
            file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
      out.write(line(key, view));
    } catch (IOException e) {
      LOG.warn("Could not keep a human view in {}", file, e);
    }
  }

  private static String line(String key, HumanView view) {
    JSONObject moves = new JSONObject();
    view.shares().forEach((move, share) -> moves.put(move, Math.round(share * 10_000) / 10_000.0));
    return new JSONObject().put("k", key).put("m", moves) + "\n";
  }

  /** Reads the file; without it the first question does. */
  synchronized void load() {
    if (loaded) return;
    loaded = true;
    if (file == null) return;
    int lines = 0;
    try {
      Files.createDirectories(file.getParent());
      if (!Files.exists(file)) return;
      try (BufferedReader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
        for (String line = in.readLine(); line != null; line = in.readLine()) {
          lines++;
          read(line);
        }
      }
      if (lines > most + most / 4) rewrite();
    } catch (IOException e) {
      LOG.warn("Could not read {}", file, e);
    }
  }

  private void read(String line) {
    try {
      JSONObject o = new JSONObject(line);
      JSONObject moves = o.getJSONObject("m");
      Map<String, Double> shares = new LinkedHashMap<>();
      for (String move : moves.keySet()) shares.put(move, moves.getDouble(move));
      views.put(o.getString("k"), new HumanView(shares));
    } catch (JSONException e) {
      // a line cut off when the app was closed
    }
  }

  private void rewrite() throws IOException {
    Path next = file.resolveSibling(file.getFileName() + ".new");
    try (Writer out = Files.newBufferedWriter(next, StandardCharsets.UTF_8)) {
      for (Map.Entry<String, HumanView> e : views.entrySet()) {
        out.write(line(e.getKey(), e.getValue()));
      }
    }
    Files.move(next, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
  }
}
