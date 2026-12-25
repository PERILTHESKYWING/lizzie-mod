package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.SkillModel;
import featurecat.lizzie.rating.SkillTrack;
import java.nio.file.Path;
import java.time.DateTimeException;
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
 * @param weeks their league weeks, oldest first; the last one is this week
 * @param stamps every seal earned
 * @param fresh the seals stamped just now
 * @param wall everybody whose level is known well enough for a name plate, and in a small library
 *     the people the player met last; strongest first
 * @param peers what players at the player's own level do on average, for the averages that have it
 * @param ranked whether any of their records names a rank; without one a kyu player reads too high
 */
public record Progress(
    LocalDate today,
    String me,
    String name,
    SkillTrack track,
    List<MyGame> games,
    List<LeagueBook.Result> weeks,
    Streak streak,
    Map<Seal, SealBook.Stamp> stamps,
    List<SealBook.Stamp> fresh,
    List<Plate> wall,
    Map<Averages.Group, Averages.Bar> peers,
    Set<LocalDate> trained,
    boolean ranked) {

  /** Folder in the library's folder for what is kept between openings. */
  public static final String FOLDER = "progress";

  /** Games and certainty a player needs for a plate on the wall. */
  static final int PLATE_GAMES = 3;

  static final double PLATE_SD = 1.3;

  /** With fewer plates than this, the people the player met last hang there as well. */
  static final int PLATES = 40;

  /** Others within this many ranks are the player's peers. */
  static final double PEER = 1.0;

  /**
   * A name plate.
   *
   * @param won games the player won against them, {@code lost} the other way round
   */
  public record Plate(
      String id, String name, double level, int games, boolean me, int won, int lost) {}

  /** A player the user can say they are. */
  public record Candidate(String id, String name, int games, double level) {}

  /** The level now. */
  public double level() {
    return track.level();
  }

  /** How far the level can be off, the engine included. */
  public double sd() {
    return Math.hypot(track.sd(), track.common());
  }

  public LeagueBook.Result week() {
    return weeks.get(weeks.size() - 1);
  }

  /** The table of a week as it stands today, or as it ended. */
  public List<LeagueWeek.Line> table(LeagueBook.Result week) {
    return week.week().table(name, level(), games, today);
  }

  public List<YearMonth> months() {
    return Month.with(games);
  }

  public Month month(YearMonth month) {
    return Month.of(month, games, trained, stamps.values(), track);
  }

  /** The games of the library as one model, solved once and asked for any player. */
  public static final class Library {
    private final Map<String, SkillTrack> tracks;
    private final Map<String, String> names = new HashMap<>();
    private final Map<Integer, PlayerRatings.Game> games = new HashMap<>();
    private final PlayerDirectory directory;

    public Library(List<PlayerRatings.Game> rated, PlayerDirectory directory) {
      this.directory = directory;
      List<SkillModel.Game> in = new ArrayList<>();
      Map<String, Map<String, Integer>> spellings = new HashMap<>();
      for (PlayerRatings.Game g : rated) {
        String b = directory.id(g.black());
        String w = directory.id(g.white());
        if (!b.isEmpty() && b.equals(w)) continue;
        spelling(spellings, b, g.black());
        spelling(spellings, w, g.white());
        games.put(g.id(), g);
        LocalDate day = day(g.date());
        in.add(
            new SkillModel.Game(
                g.id(),
                day == null ? SkillModel.NO_DAY : day.toEpochDay(),
                b,
                w,
                level(g.rating().black()),
                level(g.rating().white()),
                g.rating().black().moves(),
                g.rating().white().moves(),
                SkillModel.declared(g.blackRank()),
                SkillModel.declared(g.whiteRank()),
                PlayerRatings.outcome(g.result())));
      }
      in.sort(Comparator.comparingLong(SkillModel.Game::day).thenComparingInt(SkillModel.Game::id));
      tracks = SkillModel.fit(in);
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

    private static double level(GameRating.Side side) {
      return side.counts() ? side.rank() : Double.NaN;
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

    public PlayerRatings.Game game(int id) {
      return games.get(id);
    }

    /**
     * The progress of player {@code me}, or null when they have no graded game.
     *
     * @param folder where leagues and seals are kept
     */
    public Progress of(String me, LocalDate today, Path folder) {
      return of(me, today, folder, true);
    }

    /**
     * @param keep false while more games are being graded (see {@link LeagueBook#upTo})
     */
    public Progress of(String me, LocalDate today, Path folder, boolean keep) {
      SkillTrack track = tracks.get(me);
      if (track == null) return null;
      List<MyGame> mine = mine(me, track);
      Map<String, int[]> score = new HashMap<>();
      for (MyGame g : mine) {
        if (g.outcome() == 0) continue;
        score.computeIfAbsent(directory.id(g.opponent()), k -> new int[2])[g.won() ? 0 : 1]++;
      }
      List<Rival> rivals = new ArrayList<>();
      Set<String> hung = new java.util.LinkedHashSet<>(List.of(me));
      tracks.forEach(
          (id, t) -> {
            if (t.points().size() >= PLATE_GAMES && t.sd() <= PLATE_SD) hung.add(id);
            if (!id.equals(me) && t.points().size() >= LeagueWeek.RIVAL_GAMES) {
              rivals.add(rival(id, t));
            }
          });
      for (int i = mine.size() - 1; i >= 0 && hung.size() < PLATES; i--) {
        String id = directory.id(mine.get(i).opponent());
        if (tracks.containsKey(id)) hung.add(id);
      }
      List<Plate> wall = new ArrayList<>();
      for (String id : hung) {
        SkillTrack t = tracks.get(id);
        int[] s = score.getOrDefault(id, new int[2]);
        int count = t.points().size();
        wall.add(new Plate(id, names.get(id), t.level(), count, id.equals(me), s[0], s[1]));
      }
      wall.sort(Comparator.comparingDouble((Plate p) -> -p.level()).thenComparing(Plate::name));
      Set<LocalDate> trained = PlayDays.open(folder).days();
      Set<LocalDate> active = new java.util.HashSet<>(trained);
      for (MyGame g : mine) if (g.day() != null) active.add(g.day());
      List<LeagueBook.Result> weeks =
          LeagueBook.open(folder).upTo(today, me, track.level(), mine, rivals, keep);
      SealBook book = SealBook.open(folder);
      boolean ranked = mine.stream().map(g -> games.get(g.id())).anyMatch(Library::ranked);
      List<SealBook.Stamp> fresh =
          book.stamp(me, SealRules.of(mine, trained, ranked ? 0 : track.common()));
      return new Progress(
          today,
          me,
          names.get(me),
          track,
          mine,
          weeks,
          Streak.of(active, today),
          book.stamps(),
          fresh,
          List.copyOf(wall),
          peers(me, track.level()),
          trained,
          ranked);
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

    private Rival rival(String id, SkillTrack t) {
      List<Rival.Game> list = new ArrayList<>();
      for (SkillTrack.Point p : t.points()) {
        PlayerRatings.Game g = games.get(p.gameId());
        boolean black = directory.id(g.black()).equals(id);
        int outcome = PlayerRatings.outcome(g.result());
        if (!black) outcome = -outcome;
        list.add(
            new Rival.Game(
                Points.of(p.shown(), p.before(), outcome),
                outcome > 0,
                (black ? g.white() : g.black()).trim()));
      }
      return new Rival(id, names.get(id), t.level(), list);
    }
  }

  /** The day of an SGF date, or null when it does not name one. */
  static LocalDate day(String date) {
    String key = PlayerRatings.dateKey(date);
    if (key.length() != 8) return null;
    try {
      return LocalDate.of(
          Integer.parseInt(key.substring(0, 4)),
          Integer.parseInt(key.substring(4, 6)),
          Integer.parseInt(key.substring(6)));
    } catch (DateTimeException | NumberFormatException e) {
      return null;
    }
  }
}
