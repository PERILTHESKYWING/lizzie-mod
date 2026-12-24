package featurecat.lizzie.rating;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Games rated before, one JSON line each in a file per model, so a game is analysed once and a
 * stopped run goes on where it stopped. A game searched deeper later replaces the shallower result.
 * Appends only; a damaged line is skipped.
 */
public final class RatingStore {
  private static final Logger LOG = LoggerFactory.getLogger(RatingStore.class);

  private final Path file;
  private final Map<String, GameRating> ratings = new HashMap<>();

  /** The file ends in the middle of a line: the next one must not be glued to it. */
  private boolean cutOff;

  private RatingStore(Path file) {
    this.file = file;
  }

  /** The store in {@code folder}. */
  public static RatingStore open(Path folder) {
    RatingStore store = new RatingStore(folder.resolve(GameRater.MODEL.displayName() + ".jsonl"));
    store.load();
    return store;
  }

  private void load() {
    if (!Files.isRegularFile(file)) return;
    try {
      cutOff = endsMidLine(file);
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        if (line.isBlank()) continue;
        try {
          keep(GameRating.fromJson(new JSONObject(line)));
        } catch (JSONException e) {
          // a line cut off when the app closed mid-write
        }
      }
    } catch (IOException e) {
      LOG.warn("Could not read rated games from {}", file, e);
    }
  }

  private static boolean endsMidLine(Path file) throws IOException {
    try (var in = Files.newByteChannel(file)) {
      if (in.size() == 0) return false;
      var last = java.nio.ByteBuffer.allocate(1);
      in.position(in.size() - 1).read(last);
      return last.get(0) != '\n';
    }
  }

  private boolean keep(GameRating r) {
    GameRating old = ratings.get(r.digest());
    if (old != null && old.visits() > r.visits()) return false;
    ratings.put(r.digest(), r);
    return true;
  }

  /** The deepest rating of the record, or null. */
  public synchronized GameRating get(String digest) {
    return ratings.get(digest);
  }

  public synchronized int size() {
    return ratings.size();
  }

  public synchronized void add(GameRating rating) throws IOException {
    if (!keep(rating)) return;
    Files.createDirectories(file.getParent());
    try (BufferedWriter out =
        Files.newBufferedWriter(
            file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
      if (cutOff) out.write('\n');
      cutOff = false;
      out.write(rating.toJson().toString());
      out.write('\n');
    }
  }

  /** The key a record is stored under. */
  public static String digest(String record) {
    try {
      MessageDigest sha = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(sha.digest(record.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
