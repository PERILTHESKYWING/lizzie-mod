package featurecat.lizzie.rating;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;

/** The phone's stand-in for the desktop's store: the grades of the player's games, a line each. */
public final class RatingStore {
  private final Path file;
  private final Map<String, GameRating> ratings = new HashMap<>();

  private RatingStore(Path file) {
    this.file = file;
  }

  /** The store in {@code folder}. */
  public static RatingStore open(Path folder) {
    RatingStore store = new RatingStore(folder.resolve(GameRater.MODEL.displayName() + ".jsonl"));
    try {
      if (Files.exists(store.file)) {
        for (String line : Files.readString(store.file).split("\n")) store.read(line);
      }
    } catch (IOException e) {
      // the games are graded again
    }
    return store;
  }

  private void read(String line) {
    if (line.isBlank()) return;
    try {
      GameRating rating = GameRating.fromJson(new JSONObject(line));
      ratings.put(rating.digest(), rating);
    } catch (JSONException e) {
      // a line cut off when the page closed
    }
  }

  public GameRating get(String digest) {
    return ratings.get(digest);
  }

  public void add(GameRating rating) throws IOException {
    ratings.put(rating.digest(), rating);
    Files.createDirectories(file.getParent());
    Files.write(
        file,
        (rating.toJson() + "\n").getBytes(StandardCharsets.UTF_8),
        StandardOpenOption.CREATE,
        StandardOpenOption.APPEND);
  }
}
