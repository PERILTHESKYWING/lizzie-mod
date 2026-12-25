package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.SkillTrack;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A player's progress on their phone. The library and the engine stay at the computer: it packs the
 * graded games, the level, the wall and the book ({@link #pack}), and the phone works out from them
 * and from the training it knows of what is on show, also while the computer is off. What was
 * trained on the phone counts there at once, and in the computer's own book as soon as it hears of
 * it.
 */
public final class Pocket {
  private final String me;
  private final String name;
  private final SkillTrack track;
  private final List<MyGame> games;
  private final List<Progress.Plate> wall;
  private final Map<Averages.Group, Averages.Bar> peers;
  private final Set<LocalDate> trained;
  private final boolean ranked;
  private final Path folder;

  private Pocket(JSONObject o, Path folder) {
    this.folder = folder;
    me = o.getString("me");
    name = o.getString("name");
    ranked = o.optBoolean("ranked");
    track = new SkillTrack(points(o.getJSONArray("track")), o.optDouble("common", 0));
    games = games(o.getJSONArray("games"));
    wall = wall(o.getJSONArray("wall"));
    peers = peers(o.optJSONObject("peers"));
    trained = new HashSet<>();
    JSONArray days = o.optJSONArray("trained");
    for (int i = 0; days != null && i < days.length(); i++) {
      trained.add(LocalDate.ofEpochDay(days.getLong(i)));
    }
  }

  // ---- at the computer

  /**
   * @param folder where the player's book is kept
   */
  public static JSONObject pack(Progress p, Path folder) {
    JSONArray games = new JSONArray();
    for (MyGame g : p.games()) {
      games.put(
          new JSONArray()
              .put(g.id())
              .put(day(g.day()))
              .put(g.opponent())
              .put(number(g.opponentLevel()))
              .put(number(g.opponentKnown()))
              .put(g.opponentGames())
              .put(g.black())
              .put(g.outcome())
              .put(g.result() == null ? "" : g.result())
              .put(number(g.shown()))
              .put(number(g.before()))
              .put(number(g.after()))
              .put(number(g.sd()))
              .put(g.points())
              .put(g.rating().toJson()));
    }
    JSONArray wall = new JSONArray();
    for (Progress.Plate l : p.wall()) {
      wall.put(
          new JSONArray()
              .put(l.id())
              .put(l.name())
              .put(number(l.level()))
              .put(l.games())
              .put(l.me())
              .put(l.won())
              .put(l.lost())
              .put(day(l.then())));
    }
    JSONObject peers = new JSONObject();
    p.peers()
        .forEach(
            (group, b) ->
                peers.put(
                    group.name(),
                    new JSONArray().put(number(b.value())).put(number(b.error())).put(b.games())));
    JSONArray trained = new JSONArray();
    p.trained().stream().sorted().forEach(d -> trained.put(d.toEpochDay()));
    JSONObject book;
    synchronized (Book.LOCK) {
      book = Book.open(folder, p.me(), p.today()).json();
    }
    return new JSONObject()
        .put("me", p.me())
        .put("name", p.name())
        .put("ranked", p.ranked())
        .put("common", number(p.track().common()))
        .put("track", points(p.track()))
        .put("games", games)
        .put("wall", wall)
        .put("peers", peers)
        .put("trained", trained)
        .put("book", book);
  }

  static JSONArray points(SkillTrack track) {
    JSONArray points = new JSONArray();
    for (SkillTrack.Point t : track.points()) {
      points.put(
          new JSONArray()
              .put(t.gameId())
              .put(t.day())
              .put(number(t.before()))
              .put(number(t.level()))
              .put(number(t.sd()))
              .put(number(t.hindsight()))
              .put(number(t.hindsightSd()))
              .put(number(t.shown())));
    }
    return points;
  }

  static Object number(double v) {
    return Double.isFinite(v) ? (Object) (Math.rint(v * 10_000) / 10_000) : JSONObject.NULL;
  }

  private static Object day(LocalDate day) {
    return day == null ? JSONObject.NULL : day.toEpochDay();
  }

  // ---- at the phone

  /**
   * Takes what the computer packed, its book included; a step reached here that the computer did not
   * know of yet stays reached.
   *
   * @param folder where the phone keeps its copy of the book
   */
  public static Pocket receive(JSONObject packed, Path folder, LocalDate today) {
    Pocket pocket = new Pocket(packed, folder);
    synchronized (Book.LOCK) {
      Book book = Book.open(folder, pocket.me, today);
      Map<Feat, List<Book.Step>> here = new EnumMap<>(Feat.class);
      here.putAll(book.steps);
      int title = book.title;
      book.games.clear();
      book.stronger.clear();
      book.climbs.clear();
      book.steps.clear();
      book.read(packed.getJSONObject("book"));
      here.forEach(
          (feat, steps) -> {
            List<Book.Step> there = book.steps.get(feat);
            if (there == null || there.size() < steps.size()) book.steps.put(feat, steps);
          });
      book.title = Math.max(book.title, title);
      book.save();
    }
    return pocket;
  }

  /** The same after the app was opened again: the phone's copy of the book is the newer one. */
  public static Pocket open(JSONObject packed, Path folder) {
    return new Pocket(packed, folder);
  }

  /** What is on show, with everything that was trained until now. */
  public Progress progress(Training.Log training, LocalDate today) {
    Set<LocalDate> days = new HashSet<>(trained);
    days.addAll(PlayDays.open(folder).days());
    for (var answer : training.answers()) {
      if (Training.of(answer) != null) {
        days.add(LocalDate.ofInstant(answer.at(), training.zone()));
      }
    }
    Set<LocalDate> active = new HashSet<>(days);
    for (MyGame g : games) if (g.day() != null) active.add(g.day());
    Bookkeeper.Result account;
    synchronized (Book.LOCK) {
      Book book = Book.open(folder, me, today);
      account = Bookkeeper.account(book, training.answers(), days, training.zone());
      if (!account.news().isEmpty()) book.save();
    }
    return new Progress(
        today,
        me,
        name,
        track,
        games,
        account.ledger(),
        Streak.of(active, today),
        account.news(),
        wall,
        peers,
        Set.copyOf(days),
        ranked,
        Map.of(me, track));
  }

  static double number(JSONArray a, int i) {
    return a.isNull(i) ? Double.NaN : a.getDouble(i);
  }

  private static LocalDate day(JSONArray a, int i) {
    return a.isNull(i) ? null : LocalDate.ofEpochDay(a.getLong(i));
  }

  static List<SkillTrack.Point> points(JSONArray all) {
    List<SkillTrack.Point> points = new ArrayList<>();
    for (int i = 0; i < all.length(); i++) {
      JSONArray a = all.getJSONArray(i);
      points.add(
          new SkillTrack.Point(
              a.getInt(0),
              a.getLong(1),
              number(a, 2),
              number(a, 3),
              number(a, 4),
              number(a, 5),
              number(a, 6),
              number(a, 7)));
    }
    return points;
  }

  private static List<MyGame> games(JSONArray all) {
    List<MyGame> games = new ArrayList<>();
    for (int i = 0; i < all.length(); i++) {
      JSONArray a = all.getJSONArray(i);
      games.add(
          new MyGame(
              a.getInt(0),
              day(a, 1),
              a.getString(2),
              number(a, 3),
              number(a, 4),
              a.getInt(5),
              a.getBoolean(6),
              a.getInt(7),
              a.getString(8),
              number(a, 9),
              number(a, 10),
              number(a, 11),
              number(a, 12),
              a.getInt(13),
              GameRating.fromJson(a.getJSONObject(14))));
    }
    return List.copyOf(games);
  }

  private static List<Progress.Plate> wall(JSONArray all) {
    List<Progress.Plate> wall = new ArrayList<>();
    for (int i = 0; i < all.length(); i++) {
      JSONArray a = all.getJSONArray(i);
      wall.add(
          new Progress.Plate(
              a.getString(0),
              a.getString(1),
              number(a, 2),
              a.getInt(3),
              a.getBoolean(4),
              a.getInt(5),
              a.getInt(6),
              day(a, 7)));
    }
    return List.copyOf(wall);
  }

  /** Groups only another version knows are left out. */
  private static Map<Averages.Group, Averages.Bar> peers(JSONObject all) {
    Map<Averages.Group, Averages.Bar> peers = new EnumMap<>(Averages.Group.class);
    for (Averages.Group group : Averages.Group.values()) {
      JSONArray a = all == null ? null : all.optJSONArray(group.name());
      if (a == null) continue;
      peers.put(group, new Averages.Bar(group, number(a, 0), number(a, 1), a.getInt(2)));
    }
    return peers;
  }
}
