package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.SgfGameIndexer;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.GameRater;
import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.KifuGame;
import featurecat.lizzie.rating.LibraryLevels;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.RatingRun;
import featurecat.lizzie.rating.RatingStore;
import featurecat.lizzie.rating.Unrated;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The library's games as Progress sees them: who plays in them, the grade each one has, and why a
 * game has none. It belongs to the one thread that made it; the grades themselves are shared.
 */
final class ProgressShelf {
  private static final Logger LOG = LoggerFactory.getLogger(ProgressShelf.class);

  /** Games graded before their course was kept that one update grades again. */
  static final int OLD_GRADES = 100;

  /** Tells names apart as they are written, without anybody's list of who is who. */
  private static final PlayerDirectory NAMES = PlayerDirectory.of(List.of(), List.of());

  private final RatingRun.Records records;
  private final RatingStore store;
  private final Supplier<PlayerDirectory> people;

  private List<OpeningDatabase.GameRef> games = List.of();
  private final Map<Integer, GameRating> ratings = new HashMap<>();

  /** What the grades are filed under, for every record read once. */
  private final Map<Integer, String> digests = new HashMap<>();

  private final Map<Integer, Unrated> ungradable = new HashMap<>();
  private final Set<Integer> gradable = new HashSet<>();
  private PlayerDirectory directory = PlayerDirectory.of(List.of(), List.of());
  private final Map<String, String> ids = new HashMap<>();

  ProgressShelf(RatingRun.Records records, RatingStore store, Supplier<PlayerDirectory> people) {
    this.records = records;
    this.store = store;
    this.people = people;
  }

  // ---- filling it

  /**
   * Puts the library's games here, newest first, and asks anew who is who. A game with a date that
   * is still to come was typed wrong: it has no day here, or it would be the newest for years.
   */
  void put(List<OpeningDatabase.GameRef> all, LocalDate today) {
    LocalDate tomorrow = today.plusDays(1); // it is that day already in the east
    List<OpeningDatabase.GameRef> now = new ArrayList<>(all);
    now.replaceAll(
        g -> {
          LocalDate day = day(g.metadata());
          if (day == null || !day.isAfter(tomorrow)) return g;
          return new OpeningDatabase.GameRef(g.id(), g.metadata().withDate(""), g.hasRecord());
        });
    games = List.copyOf(now);
    named();
  }

  /** The list of who is who has changed. */
  void named() {
    directory = people.get();
    ids.clear();
  }

  /**
   * Finds the grade of a game; it may have been made elsewhere since the last look.
   *
   * @return whether its record had to be read
   */
  boolean look(OpeningDatabase.GameRef g) throws IOException {
    if (!g.hasRecord()) return false;
    String digest = digests.get(g.id());
    boolean read = digest == null;
    if (read) {
      String record = records.load(g.id());
      if (record == null) return false;
      digest = RatingStore.digest(record);
      digests.put(g.id(), digest);
    }
    GameRating r = store.get(digest);
    if (r != null) ratings.put(g.id(), r);
    return read;
  }

  void rated(int id, GameRating rating) {
    ratings.put(id, rating);
  }

  void unrated(int id, Unrated why) {
    ungradable.put(id, why);
  }

  // ---- asking it

  List<OpeningDatabase.GameRef> games() {
    return games;
  }

  PlayerDirectory directory() {
    return directory;
  }

  GameRating rating(int id) {
    return ratings.get(id);
  }

  /** Who a name stands for; asked again and again, so remembered. */
  String id(String name) {
    return ids.computeIfAbsent(name, directory::id);
  }

  boolean plays(OpeningDatabase.GameRef g, String id) {
    return !id.isEmpty()
        && (id(g.metadata().blackPlayer()).equals(id) || id(g.metadata().whitePlayer()).equals(id));
  }

  /** The games of a player, newest first. */
  List<OpeningDatabase.GameRef> of(String name) {
    String id = id(name);
    return games.stream().filter(g -> plays(g, id)).toList();
  }

  /** The games with this very name in them, whoever it is taken for. */
  List<OpeningDatabase.GameRef> under(String name) {
    String bare = NAMES.id(name);
    if (bare.isEmpty()) return List.of();
    return games.stream()
        .filter(
            g ->
                NAMES.id(g.metadata().blackPlayer()).equals(bare)
                    || NAMES.id(g.metadata().whitePlayer()).equals(bare))
        .toList();
  }

  /** How many games somebody has here. */
  long count(String name) {
    return of(name).size();
  }

  /** Everybody in the library, most games first. */
  List<ProgressFeed.Name> names() {
    return names(games);
  }

  List<ProgressFeed.Name> names(List<OpeningDatabase.GameRef> of) {
    Map<String, Map<String, Integer>> spellings = new HashMap<>();
    for (OpeningDatabase.GameRef g : of) {
      for (String name : List.of(g.metadata().blackPlayer(), g.metadata().whitePlayer())) {
        String id = id(name);
        if (!id.isEmpty()) {
          spellings.computeIfAbsent(id, k -> new HashMap<>()).merge(name.trim(), 1, Integer::sum);
        }
      }
    }
    List<ProgressFeed.Name> names = new ArrayList<>();
    spellings.forEach(
        (id, all) -> {
          String preferred = directory.preferredName(id);
          String most =
              all.entrySet().stream()
                  .max(
                      Map.Entry.<String, Integer>comparingByValue()
                          .thenComparing(Map.Entry.comparingByKey()))
                  .orElseThrow()
                  .getKey();
          int count = all.values().stream().mapToInt(Integer::intValue).sum();
          names.add(new ProgressFeed.Name(id, preferred.isEmpty() ? most : preferred, count));
        });
    names.sort(
        Comparator.comparingInt((ProgressFeed.Name n) -> -n.games())
            .thenComparing(ProgressFeed.Name::name));
    return List.copyOf(names);
  }

  /** Whether a game came from Fox. */
  static boolean fox(OpeningDatabase.GameRef g) {
    return g.metadata().source().startsWith(ProgressGames.FOX);
  }

  /** The Fox names a player's own games were fetched for. */
  List<String> accounts(String name) {
    String id = id(name);
    Set<String> accounts = new LinkedHashSet<>();
    for (OpeningDatabase.GameRef g : of(name)) {
      if (!fox(g)) continue;
      for (String side : List.of(g.metadata().blackPlayer(), g.metadata().whitePlayer())) {
        if (id(side).equals(id)) accounts.add(side.trim());
      }
    }
    return List.copyOf(accounts);
  }

  /** The day before a player's newest Fox game: the day itself may have brought more since. */
  LocalDate lastFoxDay(String name) {
    LocalDate last = null;
    for (OpeningDatabase.GameRef g : of(name)) {
      LocalDate day = fox(g) ? day(g.metadata()) : null;
      if (day != null && (last == null || day.isAfter(last))) last = day;
    }
    return last == null ? null : last.minusDays(1);
  }

  /** The day a game was played, or null when its record says less than that. */
  static LocalDate day(GameMetadata m) {
    return LibraryLevels.day(m.date());
  }

  // ---- what is left to grade

  /** A player's games the engine still has to look at, newest first. */
  List<Integer> waiting(String name, int visits) {
    List<Integer> fresh = new ArrayList<>();
    List<Integer> old = new ArrayList<>();
    for (OpeningDatabase.GameRef g : of(name)) {
      GameRating r = ratings.get(g.id());
      if (r == null) {
        if (gradable(g)) fresh.add(g.id());
      } else if (r.story() == null && r.visits() <= visits && old.size() < OLD_GRADES) {
        old.add(g.id());
      }
    }
    fresh.addAll(old);
    return fresh;
  }

  /** Whether a run at so many visits would look at a game. */
  boolean waits(OpeningDatabase.GameRef g, int visits) {
    if (!g.hasRecord() || ungradable.containsKey(g.id())) return false;
    GameRating r = ratings.get(g.id());
    return r == null || r.visits() < visits;
  }

  boolean gradable(OpeningDatabase.GameRef g) {
    return why(g) == null;
  }

  /** Why a game cannot be graded, or null when it can. Reads its record the first time. */
  Unrated why(OpeningDatabase.GameRef g) {
    if (!g.hasRecord()) return Unrated.NO_RECORD;
    Unrated known = ungradable.get(g.id());
    if (known != null || gradable.contains(g.id())) return known;
    Unrated why;
    try {
      String record = records.load(g.id());
      why = record == null ? Unrated.NO_RECORD : GameRater.unrated(KifuGame.parse(record));
    } catch (IOException | IllegalArgumentException e) {
      LOG.debug("Game {} cannot be graded", g.id(), e);
      why = Unrated.UNREADABLE;
    }
    if (why == null) gradable.add(g.id());
    else ungradable.put(g.id(), why);
    return why;
  }

  /**
   * The newest games of some people that have to be graded for each to have so many.
   *
   * @param enough graded games one of them needs
   */
  List<Integer> missing(List<String> names, int enough) {
    List<Integer> missing = new ArrayList<>();
    for (String name : names) {
      int left = enough;
      for (OpeningDatabase.GameRef g : of(name)) {
        if (left == 0) break;
        if (ratings.containsKey(g.id())) left--;
        else if (waits(g, 1) && gradable(g)) {
          left--;
          if (!missing.contains(g.id())) missing.add(g.id());
        }
      }
    }
    return missing;
  }

  // ---- what they say

  Progress.Library library(IntPredicate counts) {
    List<PlayerRatings.Game> graded = new ArrayList<>();
    for (OpeningDatabase.GameRef ref : games) {
      GameRating r = ratings.get(ref.id());
      if (r != null && counts.test(ref.id())) graded.add(graded(ref, r));
    }
    return new Progress.Library(graded, directory);
  }

  /** A library game with its grade. */
  static PlayerRatings.Game graded(OpeningDatabase.GameRef ref, GameRating r) {
    GameMetadata m = ref.metadata();
    boolean partial = fox(ref) && r.totalMoves() == SgfGameIndexer.PREFIX_MOVES;
    return new PlayerRatings.Game(
        ref.id(),
        m.date(),
        m.blackPlayer(),
        m.whitePlayer(),
        m.blackRank(),
        m.whiteRank(),
        m.result(),
        partial,
        r);
  }
}
