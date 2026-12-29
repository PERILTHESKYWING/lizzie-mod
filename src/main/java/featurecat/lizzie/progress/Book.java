package featurecat.lizzie.progress;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a player has earned, one file per player. It opens on their first day: games from before
 * that day set their level and fill the graphs, but earn nothing, so a library that is loaded in
 * one go does not hand out years of achievements. A game goes in once, with the points it had then,
 * and a step of an achievement stays once it is in: neither a new estimate nor a new rule takes it
 * away, only a game that turns out not to count. Training is not in here; it is counted from the
 * answer log.
 *
 * <p>Used by one thread at a time; {@link #LOCK} guards the files between the progress window and
 * the drills.
 */
final class Book {
  private static final Logger LOG = LoggerFactory.getLogger(Book.class);

  /** Held while a book is read, brought up to date and written. */
  static final Object LOCK = new Object();

  static final String FOLDER = "books";

  /** Names the book that training goes to: that of the player who was shown last. */
  static final String MINE = "mine.json";

  /**
   * A game that counts.
   *
   * @param key tells it from every other, also when the library has numbered it anew
   * @param marks the achievements of the {@link Feat.Group#GAMES} kind that it counts towards by
   *     itself
   */
  record Game(
      String key, LocalDate day, int outcome, String opponent, int points, Set<Feat> marks) {
    Game {
      marks = marks.isEmpty() ? EnumSet.noneOf(Feat.class) : EnumSet.copyOf(marks);
    }

    boolean won() {
      return outcome > 0;
    }
  }

  /** A step that was reached. */
  record Step(LocalDate day, int bonus) {}

  private final Path folder;
  private final Path file;

  /** The book of nobody that this one took over; it goes once this one is written. */
  private Path adopted;

  /** Something else holds the file just now: what is in it must not be written over. */
  private boolean held;

  final String player;
  LocalDate since;

  /** The title the player has been told about. */
  int title;

  final Map<String, Game> games = new LinkedHashMap<>();

  /** The months that made the player stronger for sure. */
  final Set<YearMonth> stronger = new TreeSet<>();

  /** The day each rank above the first day's level was reached. */
  final List<LocalDate> climbs = new ArrayList<>();

  final Map<Feat, List<Step>> steps = new EnumMap<>(Feat.class);

  /** Other ids of the player whose books are in this one. */
  private final Set<String> also = new TreeSet<>();

  private Book(Path folder, String player) {
    this.folder = folder;
    this.player = player;
    this.file = folder.resolve(FOLDER).resolve(name(player));
  }

  private static String name(String player) {
    try {
      byte[] hash =
          MessageDigest.getInstance("SHA-256").digest(player.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash, 0, 8) + ".json";
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** The book of {@code player}, opened today when there is none yet. */
  static Book open(Path folder, String player, LocalDate today) {
    Book book = new Book(folder, player);
    if (!Files.isRegularFile(book.file)) {
      // whoever trained before saying who they are keeps what that earned
      Book nameless = new Book(folder, "");
      if (!player.isEmpty() && Files.isRegularFile(nameless.file)) {
        nameless.load();
        book.since = nameless.since;
        book.title = nameless.title;
        book.steps.putAll(nameless.steps);
        book.adopted = nameless.file;
      }
    } else {
      book.load();
    }
    if (book.since == null) book.since = today;
    return book;
  }

  /**
   * The book of {@code player}, with what they earned while they went by one of their other ids:
   * who is shown under another name after two names were joined is still the same person.
   */
  static Book open(Path folder, String player, Collection<String> others, LocalDate today) {
    Book book = open(folder, player, today);
    for (String id : others) {
      Book other = new Book(folder, id);
      if (book.also.contains(id) || !Files.isRegularFile(other.file)) continue;
      other.load();
      if (other.since == null) continue;
      book.join(other);
      book.also.add(id);
    }
    return book;
  }

  private void join(Book other) {
    if (other.since.isBefore(since)) since = other.since;
    title = Math.max(title, other.title);
    other.games.forEach(games::putIfAbsent);
    stronger.addAll(other.stronger);
    if (other.climbs.size() > climbs.size()) {
      climbs.clear();
      climbs.addAll(other.climbs);
    }
    other.steps.forEach(
        (feat, there) -> {
          List<Step> here = steps.get(feat);
          if (here == null || here.size() < there.size()) steps.put(feat, there);
        });
    also.addAll(other.also);
  }

  Path file() {
    return file;
  }

  /** The book training goes to. */
  static Book mine(Path folder, LocalDate today) {
    String player = "";
    Path pointer = folder.resolve(MINE);
    if (Files.isRegularFile(pointer)) {
      try {
        player =
            new JSONObject(Files.readString(pointer, StandardCharsets.UTF_8)).optString("player");
      } catch (IOException | JSONException e) {
        LOG.warn("Could not read {}", pointer, e);
      }
    }
    return open(folder, player, today);
  }

  private void load() {
    try {
      read(new JSONObject(Files.readString(file, StandardCharsets.UTF_8)));
    } catch (JSONException | DateTimeException | CharacterCodingException e) {
      LOG.warn("Could not read all of {}", file, e);
      keepBroken();
    } catch (IOException e) {
      LOG.warn("Could not read {} now", file, e);
      held = true;
    }
  }

  /** Takes over what {@link #json} wrote. */
  void read(JSONObject o) {
    since = LocalDate.parse(o.getString("since"));
    title = o.optInt("title");
    JSONArray all = o.optJSONArray("games");
    for (int i = 0; all != null && i < all.length(); i++) {
      JSONObject g = all.getJSONObject(i);
      games.put(
          g.getString("key"),
          new Game(
              g.getString("key"),
              LocalDate.parse(g.getString("day")),
              g.getInt("outcome"),
              g.optString("opponent"),
              g.getInt("points"),
              feats(g.optJSONArray("marks"))));
    }
    JSONArray months = o.optJSONArray("stronger");
    for (int i = 0; months != null && i < months.length(); i++) {
      stronger.add(YearMonth.parse(months.getString(i)));
    }
    JSONArray ranks = o.optJSONArray("climbs");
    for (int i = 0; ranks != null && i < ranks.length(); i++) {
      climbs.add(LocalDate.parse(ranks.getString(i)));
    }
    JSONArray names = o.optJSONArray("also");
    for (int i = 0; names != null && i < names.length(); i++) also.add(names.getString(i));
    JSONObject reached = o.optJSONObject("steps");
    for (String name : reached == null ? Set.<String>of() : reached.keySet()) {
      Feat feat = feat(name);
      if (feat == null) continue;
      List<Step> list = new ArrayList<>();
      JSONArray days = reached.getJSONArray(name);
      for (int i = 0; i < Math.min(days.length(), Feat.STEPS); i++) {
        JSONObject s = days.getJSONObject(i);
        list.add(new Step(LocalDate.parse(s.getString("day")), s.getInt("bonus")));
      }
      steps.put(feat, list);
    }
  }

  /** What cannot be read is put aside, not written over. */
  private void keepBroken() {
    try {
      Files.copy(
          file,
          file.resolveSibling(file.getFileName() + ".broken"),
          StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("Could not keep a copy of {}", file, e);
    }
  }

  private static Feat feat(String name) {
    try {
      return Feat.valueOf(name);
    } catch (IllegalArgumentException e) {
      return null; // from another version
    }
  }

  private static Set<Feat> feats(JSONArray names) {
    Set<Feat> feats = EnumSet.noneOf(Feat.class);
    for (int i = 0; names != null && i < names.length(); i++) {
      Feat feat = feat(names.getString(i));
      if (feat != null) feats.add(feat);
    }
    return feats;
  }

  /** Everything in the book. */
  JSONObject json() {
    JSONArray all = new JSONArray();
    for (Game g : games.values()) {
      JSONArray marks = new JSONArray();
      for (Feat f : g.marks()) marks.put(f.name());
      all.put(
          new JSONObject()
              .put("key", g.key())
              .put("day", g.day().toString())
              .put("outcome", g.outcome())
              .put("opponent", g.opponent())
              .put("points", g.points())
              .put("marks", marks));
    }
    JSONArray months = new JSONArray();
    for (YearMonth m : stronger) months.put(m.toString());
    JSONArray ranks = new JSONArray();
    for (LocalDate d : climbs) ranks.put(d.toString());
    JSONObject reached = new JSONObject();
    steps.forEach(
        (feat, list) -> {
          JSONArray days = new JSONArray();
          for (Step s : list) {
            days.put(new JSONObject().put("day", s.day().toString()).put("bonus", s.bonus()));
          }
          reached.put(feat.name(), days);
        });
    return new JSONObject()
        .put("player", player)
        .put("since", since.toString())
        .put("title", title)
        .put("games", all)
        .put("stronger", months)
        .put("climbs", ranks)
        .put("also", new JSONArray(also))
        .put("steps", reached);
  }

  /** Writes the book, and that training goes to it from now on. */
  void save() {
    if (held) return;
    try {
      write(file, json());
      write(folder.resolve(MINE), new JSONObject().put("player", player));
      if (adopted != null) Files.deleteIfExists(adopted);
      adopted = null;
    } catch (IOException e) {
      LOG.warn("Could not save {}", file, e);
    }
  }

  private static void write(Path file, JSONObject o) throws IOException {
    Files.createDirectories(file.getParent());
    Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
    Files.writeString(tmp, o.toString(), StandardCharsets.UTF_8);
    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
  }
}
