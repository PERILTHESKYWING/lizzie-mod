package featurecat.lizzie.gui;

import featurecat.lizzie.rating.RatingStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The page of games on the player's phone: what it shows, and what the player asks for there. It
 * belongs to the thread of {@link ProgressForPhone}.
 */
final class GamesForPhone {
  private static final Logger LOG = LoggerFactory.getLogger(GamesForPhone.class);

  /** All kifus of one time together. */
  static final long MOST_BYTES = 64L << 20;

  /** The search in the opponents' games, which goes on without any window. */
  interface Scout {
    ScoutState state();

    void on(boolean on);

    void depth(int depth);
  }

  private final ProgressTexts texts;
  private ProgressGames games;
  private JSONObject packed;
  private String mark = "";

  // kifus that are on their way
  private Path folder;
  private final List<Path> files = new ArrayList<>();
  private long bytes;

  GamesForPhone(ProgressTexts texts) {
    this.texts = texts;
  }

  void heard(ProgressGames now) {
    games = now;
    packed = null;
  }

  void forget() {
    games = null;
    packed = null;
    mark = "";
    if (folder != null) delete(folder);
    begin(null);
  }

  /** Adds what the page shows to an answer, unless the phone has the same already. */
  JSONObject show(JSONObject answer, String have) {
    if (games == null) return answer;
    if (packed == null) {
      packed = PocketGames.pack(games);
      mark = RatingStore.digest(packed.toString()).substring(0, 16);
    }
    if (mark.equals(have)) return answer;
    return answer.put("games", packed).put("mark", mark);
  }

  /**
   * Does what the phone asks for.
   *
   * @return false when it only wants to see the games
   */
  boolean act(JSONObject what, ProgressFeed feed, Scout scout) throws IOException {
    switch (what.optString("act")) {
      case "undo" -> feed.undo();
      case "date" -> feed.date(what.getInt("game"), LocalDate.parse(what.getString("day")));
      case "side" -> feed.side(what.getInt("game"), what.getBoolean("black"));
      case "alsoMe" -> feed.alsoMe(what.getString("name"));
      case "noneOfThem" -> feed.noneOfThem();
      case "addFox" -> feed.account(what.getString("name").strip());
      case "removeFox" -> feed.notMe(what.getString("name"));
      case "removeFolder" -> feed.unwatch(Path.of(what.getString("path")));
      case "take" ->
          feed.take(
              what.getString("sgf"),
              texts.get(what.optBoolean("board") ? "games.onBoard" : "games.copied"),
              texts.get("games.mine"));
      case "bring" -> bring(what, feed);
      case "opponents" -> scout.on(what.getBoolean("on"));
      case "depth" ->
          scout.depth(Math.floorMod(what.getInt("depth"), PlayerStrengthChoices.DEPTHS.length));
      default -> {
        return false;
      }
    }
    return true;
  }

  private void begin(Path in) {
    folder = in;
    files.clear();
    bytes = 0;
  }

  /**
   * Kifus come in pieces, as a message of the phone may be only so long: a list of [name, content
   * in Base64, whether it goes on with the one before]. With the last of them they are taken in.
   */
  private void bring(JSONObject what, ProgressFeed feed) throws IOException {
    if (what.optBoolean("first") || folder == null) {
      if (folder != null) delete(folder);
      begin(Files.createTempDirectory("lizzie-phone"));
    }
    JSONArray parts = what.getJSONArray("files");
    for (int i = 0; i < parts.length(); i++) {
      JSONArray part = parts.getJSONArray(i);
      byte[] content = Base64.getDecoder().decode(part.getString(1));
      bytes += content.length;
      if (bytes > MOST_BYTES) {
        delete(folder);
        begin(null);
        throw new IllegalStateException("That is too much at once. Add these games on your PC.");
      }
      if (part.optBoolean(2) && !files.isEmpty()) {
        Files.write(files.get(files.size() - 1), content, StandardOpenOption.APPEND);
        continue;
      }
      // two may have the same name
      Path in = Files.createDirectory(folder.resolve(Integer.toString(files.size())));
      Path file = in.resolve(name(part.getString(0)));
      Files.write(file, content);
      files.add(file);
    }
    if (!what.optBoolean("last")) return;
    Path done = folder;
    feed.bring(List.copyOf(files), texts.get("games.mine"), () -> delete(done));
    begin(null);
  }

  /** The name of a file on the phone as one this computer can have; its date may stand in it. */
  static String name(String there) {
    String name = there.substring(Math.max(there.lastIndexOf('/'), there.lastIndexOf('\\')) + 1);
    name = name.replaceAll("[:*?\"<>|\\p{Cntrl}]", "_").strip();
    while (name.endsWith(".")) name = name.substring(0, name.length() - 1).strip();
    if (name.length() > 120) name = name.substring(name.length() - 120);
    String bare = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
    boolean taken = bare.toUpperCase(Locale.ROOT).matches("|CON|PRN|AUX|NUL|(COM|LPT)[0-9]");
    return taken ? "_" + name : name;
  }

  private static void delete(Path folder) {
    try (Stream<Path> all = Files.walk(folder)) {
      for (Path p : all.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
    } catch (IOException e) {
      LOG.warn("Could not delete {}", folder, e);
    }
  }
}
