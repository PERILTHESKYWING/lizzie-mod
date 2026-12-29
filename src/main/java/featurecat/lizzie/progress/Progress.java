package featurecat.lizzie.progress;

import featurecat.lizzie.rating.LibraryLevels;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.SkillModel;
import featurecat.lizzie.rating.SkillTrack;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything the progress window shows, worked out at one moment from the graded games of the
 * library: who everybody is, how strong they are and were, and what the player's own games earned.
 * Nothing here changes afterwards, so it can be made on a worker thread and shown on the event
 * thread.
 *
 * @param me the player's id in the library
 * @param name their name
 * @param track their level over time
 * @param games their games, oldest first
 * @param ledger what they have earned since their first day
 * @param fresh what they have not been told yet
 * @param wall everybody whose level is known well enough for a name plate, and in a small library
 *     the people the player met last; strongest first
 * @param peers what players at the player's own level do on average, for the averages that have it
 * @param ranked whether any of their records names a rank; without one a kyu player reads too high
 * @param tracks the level over time of everybody on the wall
 */
public record Progress(
    LocalDate today,
    String me,
    String name,
    SkillTrack track,
    List<MyGame> games,
    Ledger ledger,
    Streak streak,
    List<Ledger.News> fresh,
    List<Plate> wall,
    Map<Averages.Group, Averages.Bar> peers,
    Set<LocalDate> trained,
    boolean ranked,
    Map<String, SkillTrack> tracks) {

  /** Folder in the library's folder for what is kept between openings. */
  public static final String FOLDER = "progress";

  /** Games and certainty a player needs for a plate on the wall. */
  static final int PLATE_GAMES = 3;

  static final double PLATE_SD = 1.3;

  /** With fewer plates than this, the people the player met last hang there as well. */
  static final int PLATES = 40;

  /** How many months back the player's earlier plates look, and how far they have to have moved. */
  private static final int[] EARLIER = {3, 6, 12, 24, 36};

  static final double MOVED = 0.3;

  /** Others within this many ranks are the player's peers. */
  static final double PEER = 1.0;

  /**
   * A name plate.
   *
   * @param won games the player won against them, {@code lost} the other way round
   * @param then null for a player of today; the player's own plates of earlier say of when
   */
  public record Plate(
      String id,
      String name,
      double level,
      int games,
      boolean me,
      int won,
      int lost,
      LocalDate then) {
    /** The player's plate of today. */
    public boolean own() {
      return me && then == null;
    }
  }

  /** A player the user can say they are. */
  public record Candidate(String id, String name, int games, double level) {}

  /** The level now. */
  public double level() {
    return track.level();
  }

  /** How far the level can be off, the engine included. */
  public double sd() {
    return track.unsure();
  }

  /**
   * Takes back what a game brought in, before its date is corrected or it leaves the library; with
   * a date that still counts it goes in anew.
   *
   * @param folder where the player's book is kept
   */
  public void unearn(Path folder, MyGame game) {
    synchronized (Book.LOCK) {
      Book book = Book.open(folder, me, today);
      Bookkeeper.leave(book, game);
      book.save();
    }
  }

  public List<YearMonth> months() {
    return Month.with(games);
  }

  public Month month(YearMonth month) {
    return Month.of(month, games, trained, ledger, track);
  }

  /** The games of the library as one model, solved once and asked for any player. */
  public static final class Library {
    private final Map<String, SkillTrack> tracks;
    private final Map<String, String> names = new HashMap<>();
    private final Map<Integer, PlayerRatings.Game> games = new HashMap<>();
    private final PlayerDirectory directory;
    private final List<PlayerRatings.Game> rated;

    public Library(List<PlayerRatings.Game> rated, PlayerDirectory directory) {
      this.directory = directory;
      this.rated = List.copyOf(rated);
      Map<String, Map<String, Integer>> spellings = new HashMap<>();
      for (PlayerRatings.Game g : rated) {
        String b = directory.id(g.black());
        String w = directory.id(g.white());
        if (!b.isEmpty() && b.equals(w)) continue;
        spelling(spellings, b, g.black());
        spelling(spellings, w, g.white());
        games.put(g.id(), g);
      }
      tracks = LibraryLevels.of(rated, directory::id);
      for (String id : tracks.keySet()) {
        String preferred = directory.preferredName(id);
        names.put(
            id,
            preferred.isEmpty()
                ? spellings.get(id).entrySet().stream()
                    .max(
                        Map.Entry.<String, Integer>comparingByValue()
                            .thenComparing(Map.Entry.comparingByKey()))
                    .orElseThrow()
                    .getKey()
                : preferred);
      }
    }

    private static void spelling(Map<String, Map<String, Integer>> all, String id, String name) {
      if (!id.isEmpty()) {
        all.computeIfAbsent(id, k -> new HashMap<>()).merge(name.trim(), 1, Integer::sum);
      }
    }

    /** Everybody in the library, most games first. */
    public List<Candidate> players() {
      List<Candidate> all = new ArrayList<>();
      tracks.forEach(
          (id, t) -> all.add(new Candidate(id, names.get(id), t.points().size(), t.level())));
      all.sort(Comparator.comparingInt((Candidate c) -> -c.games()).thenComparing(Candidate::name));
      return all;
    }

    public PlayerDirectory directory() {
      return directory;
    }

    public SkillTrack track(String id) {
      return tracks.get(id);
    }

    /** The level over time of everybody with a graded game. */
    public Map<String, SkillTrack> tracks() {
      return java.util.Collections.unmodifiableMap(tracks);
    }

    /** Everybody with a graded game, with what their games say about them. */
    public PlayerRatings.Table table() {
      return PlayerRatings.of(rated, directory, tracks);
    }

    public PlayerRatings.Game game(int id) {
      return games.get(id);
    }

    /**
     * The progress of player {@code me}, or null when they have no graded game.
     *
     * @param folder where the player's book is kept
     * @param training every answer given in training, and the days the days are counted by
     * @param keep false while more games are being graded: what is worked out from half of the
     *     games must not go into the book
     */
    public Progress of(
        String me, LocalDate today, Path folder, Training.Log training, boolean keep) {
      SkillTrack track = tracks.get(me);
      if (track == null) return null;
      List<MyGame> mine = mine(me, track);
      Map<String, int[]> score = new HashMap<>();
      for (MyGame g : mine) {
        if (g.outcome() == 0) continue;
        score.computeIfAbsent(directory.id(g.opponent()), k -> new int[2])[g.won() ? 0 : 1]++;
      }
      Set<String> hung = new java.util.LinkedHashSet<>(List.of(me));
      for (String name : Rivals.open(folder).names()) {
        String id = directory.id(name);
        if (tracks.containsKey(id)) hung.add(id);
      }
      // those the player has met most come first: a large library knows more people than a wall
      // holds
      tracks.entrySet().stream()
          .filter(e -> e.getValue().points().size() >= PLATE_GAMES && e.getValue().sd() <= PLATE_SD)
          .map(Map.Entry::getKey)
          .sorted(
              Comparator.comparingInt((String id) -> -met(score, id))
                  .thenComparingInt(id -> -tracks.get(id).points().size())
                  .thenComparing(Comparator.naturalOrder()))
          .filter(id -> !hung.contains(id))
          .limit(Math.max(0, PLATES - hung.size()))
          .toList()
          .forEach(hung::add);
      for (int i = mine.size() - 1; i >= 0 && hung.size() < PLATES; i--) {
        String id = directory.id(mine.get(i).opponent());
        if (tracks.containsKey(id)) hung.add(id);
      }
      List<Plate> wall = new ArrayList<>();
      for (String id : hung) {
        SkillTrack t = tracks.get(id);
        int[] s = score.getOrDefault(id, new int[2]);
        int count = t.points().size();
        wall.add(new Plate(id, names.get(id), t.level(), count, id.equals(me), s[0], s[1], null));
      }
      wall.addAll(earlier(me, track, today));
      wall.sort(Comparator.comparingDouble((Plate p) -> -p.level()).thenComparing(Plate::name));
      Set<LocalDate> trained = new java.util.HashSet<>(PlayDays.open(folder).days());
      for (var answer : training.answers()) {
        if (Training.of(answer) == null) continue;
        trained.add(LocalDate.ofInstant(answer.at(), training.zone()));
      }
      Set<LocalDate> active = new java.util.HashSet<>(trained);
      for (MyGame g : mine) if (g.day() != null) active.add(g.day());
      Bookkeeper.Result account;
      synchronized (Book.LOCK) {
        Book book = Book.open(folder, me, directory.others(me), today);
        Bookkeeper.enter(book, mine, track, today);
        account = Bookkeeper.account(book, training.answers(), trained, training.zone());
        if (keep) book.save();
      }
      boolean ranked = mine.stream().map(g -> games.get(g.id())).anyMatch(Library::ranked);
      Map<String, SkillTrack> shown = new HashMap<>();
      for (String id : hung) shown.put(id, tracks.get(id));
      return new Progress(
          today,
          me,
          names.get(me),
          track,
          mine,
          account.ledger(),
          Streak.of(active, today),
          keep ? account.news() : List.of(),
          List.copyOf(wall),
          peers(me, track.level()),
          Set.copyOf(trained),
          ranked,
          Map.copyOf(shown));
    }

    private static int met(Map<String, int[]> score, String id) {
      int[] s = score.get(id);
      return s == null ? 0 : s[0] + s[1];
    }

    /** The player's plates of earlier: where they stood, as far as it was another place. */
    private List<Plate> earlier(String me, SkillTrack track, LocalDate today) {
      List<Plate> plates = new ArrayList<>();
      double next = track.level();
      for (int months : EARLIER) {
        LocalDate day = today.minusMonths(months);
        SkillTrack.Point then = track.on(day.toEpochDay());
        if (then == null || track.points().indexOf(then) + 1 < PLATE_GAMES) break;
        if (Math.abs(then.hindsight() - next) < MOVED) continue;
        next = then.hindsight();
        int games = track.points().indexOf(then) + 1;
        plates.add(new Plate(me, names.get(me), next, games, true, 0, 0, day));
      }
      return plates;
    }

    private static boolean ranked(PlayerRatings.Game g) {
      return Double.isFinite(SkillModel.declared(g.blackRank()))
          || Double.isFinite(SkillModel.declared(g.whiteRank()));
    }

    private Map<Averages.Group, Averages.Bar> peers(String me, double level) {
      List<Averages.Side> sides = new ArrayList<>();
      tracks.forEach(
          (id, t) -> {
            if (id.equals(me)) return;
            for (SkillTrack.Point p : t.points()) {
              PlayerRatings.Game g = games.get(p.gameId());
              boolean black = directory.id(g.black()).equals(id);
              if (!(Math.abs(known(t, p, black) - level) <= PEER)) continue;
              int outcome = PlayerRatings.outcome(g.result());
              sides.add(new Averages.Side(black, black ? outcome : -outcome, g.rating().story()));
            }
          });
      Map<Averages.Group, Averages.Bar> peers = new java.util.EnumMap<>(Averages.Group.class);
      for (Averages.Split split : List.of(Averages.Split.STAGE, Averages.Split.LEAD)) {
        for (Averages.Bar b : Averages.sides(split, sides)) {
          if (b.games() >= 20) peers.put(b.group(), b);
        }
      }
      return peers;
    }

    /**
     * A player's level at one of their games as other games and their rank tell it. With one or two
     * games the estimate is mostly that game itself: whoever won it would look stronger.
     */
    private double known(SkillTrack track, SkillTrack.Point p, boolean black) {
      if (track.points().size() >= PLATE_GAMES) return p.hindsight();
      PlayerRatings.Game g = games.get(p.gameId());
      boolean ranked = Double.isFinite(SkillModel.declared(black ? g.blackRank() : g.whiteRank()));
      return ranked ? p.before() : Double.NaN;
    }

    private List<MyGame> mine(String me, SkillTrack track) {
      List<MyGame> mine = new ArrayList<>();
      for (SkillTrack.Point p : track.points()) {
        PlayerRatings.Game g = games.get(p.gameId());
        boolean black = directory.id(g.black()).equals(me);
        String other = black ? g.white() : g.black();
        SkillTrack theirs = tracks.get(directory.id(other));
        SkillTrack.Point then =
            theirs == null
                ? null
                : theirs.points().stream()
                    .filter(x -> x.gameId() == p.gameId())
                    .findFirst()
                    .orElse(null);
        int outcome = PlayerRatings.outcome(g.result());
        if (!black) outcome = -outcome;
        mine.add(
            new MyGame(
                g.id(),
                p.day() == SkillModel.NO_DAY ? null : LocalDate.ofEpochDay(p.day()),
                other.trim(),
                then == null ? Double.NaN : then.hindsight(),
                then == null ? Double.NaN : known(theirs, then, !black),
                theirs == null ? 0 : theirs.points().size(),
                black,
                outcome,
                g.result(),
                p.shown(),
                p.before(),
                p.level(),
                p.sd(),
                Points.of(p.shown(), p.before(), outcome),
                g.rating()));
      }
      return List.copyOf(mine);
    }
  }
}
