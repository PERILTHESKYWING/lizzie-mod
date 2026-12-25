package featurecat.lizzie.rating;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out every player's level over time from the graded games of a library, all players at once.
 *
 * <p>A graded game says at which level each side played it, but one game is a poor witness: on
 * 4,478 graded sides with known ranks (data/strength_calibration) a single grade misses by two to
 * three ranks up to low professional level. Averaging the grades leaves seven things on the table,
 * which this model uses:
 *
 * <ul>
 *   <li><b>What a grade means.</b> The grading model was trained on dan players only. On Fox games
 *       from 11 kyu to 9 dan, engine and visits as in this app, it reads a 10 kyu as 1 dan and a 1
 *       kyu as 3 dan: five kyu ranks move a grade by one. {@link #reading} is that scale, so a kyu
 *       player's grade moves their level little, and a dan player's fully.
 *   <li><b>The engine.</b> A small network at few visits misses mistakes and reads everybody
 *       higher. The ranks in the records tell by how much.
 *   <li><b>The ranks in the records.</b> A server's rank says a lot about a kyu player, and a
 *       promotion counts when it comes.
 *   <li><b>The game itself.</b> A wild game reads low and a quiet one high for both players at once
 *       (correlation {@link #SHARED} between the two sides). What the opponent showed against their
 *       own level tells how the game read, and that part is taken out.
 *   <li><b>Length.</b> Short games read high and say less.
 *   <li><b>The result.</b> Winning against a strong player is evidence too, about as much as a
 *       fifth of a grade.
 *   <li><b>Time.</b> Players change, so old games fade.
 * </ul>
 *
 * <p>Each player's level is a random walk read through noisy games (a Kalman filter and smoother);
 * the players are solved in turn against each other's current levels until they settle. Every level
 * comes with how unsure it is, so callers can tell progress from luck.
 */
public final class SkillModel {
  /** The day of a game whose record has no date. */
  public static final long NO_DAY = Long.MIN_VALUE;

  /** How much of one side's surprise the other side of the same game shares. */
  static final double SHARED = 0.42;

  // Ranks a level drifts in half a year (one standard deviation): kyu players climb fast.
  private static final double[] CLIMBS = {-8, -2, 1, 4.5};
  private static final double[] RANKS = {4, 3, 1, 0.5};

  /** Log-odds of winning per rank of difference: one rank better wins about 68% of even games. */
  static final double RESULT_SLOPE = 0.75;

  /** Uncertainty before the first game, with a rank in the record and without. */
  static final double DECLARED_SD = 1.5;

  static final double UNKNOWN_SD = 3.0;

  /** How far a server's rank is off for a player it has known for a while. */
  static final double SERVER_SD = 1.2;

  /** Games after which a rank that did not change is taken as said again. */
  private static final int AGAIN = 12;

  /** A grade this many standard deviations off counts half: one collapse is not a new level. */
  private static final double TAIL = 5;

  private static final int ROUNDS = 10;

  // The spread of one game's grade by level, from players with several games in the data.
  private static final double[] LEVELS = {-6, 1.5, 3.5, 5.5, 7.5, 9.5, 10.5, 11.5};
  private static final double[] SPREADS = {1.5, 1.9, 2.2, 2.4, 2.3, 1.8, 1.0, 0.75};

  // The grade that players of a level get on average.
  private static final double[] STEPS = {
    -19.5, 1.5, 2.5, 3.5, 4.5, 5.5, 6.5, 7.5, 8.5, 9.5, 10.5, 11.5, 12.5
  };
  private static final double[] READS = {
    -2.0, 2.1, 2.55, 3.4, 4.3, 5.35, 6.5, 7.5, 8.35, 9.2, 9.9, 10.9, 11.9
  };

  /**
   * Players with a rank in their records it takes to believe half of what they say of the engine.
   */
  private static final double DOUBT = 13;

  /**
   * How far all grades of one engine can be off together before any rank tells: a b10 network at 32
   * visits reads Fox players this much too high.
   */
  private static final double ENGINE_SD = 1.4;

  /** Players with a rank it takes to halve that in variance: a player's own mean is off by 2.2. */
  private static final double ENGINE_DOUBT = 2.5;

  // Judged moves of a side: how much higher the grade reads, and how much wider it spreads.
  private static final double[] MOVES = {40, 57, 70, 80, 90};
  private static final double[] LONGER = {1.3, 1.0, 0.25, 0.05, -0.2};
  private static final double[] WIDER = {1.5, 1.34, 1.13, 1.1, 1.0};

  /**
   * A graded game.
   *
   * @param day epoch day, or {@link #NO_DAY}
   * @param black the player's id, "" for nobody
   * @param blackLevel the level Black's moves were graded at, NaN when they do not count
   * @param blackMoves Black's judged moves
   * @param declaredBlack the rank the record gives Black, see {@link #declared(String)}
   * @param outcome 1 when Black won, -1 when White won, 0 when unknown or drawn
   */
  public record Game(
      int id,
      long day,
      String black,
      String white,
      double blackLevel,
      double whiteLevel,
      int blackMoves,
      int whiteMoves,
      double declaredBlack,
      double declaredWhite,
      int outcome) {}

  /** One player's side of a game while the model runs. */
  private static final class Entry {
    final Game game;
    final boolean black;
    final long day;
    final double wide;
    double grade;
    Entry other;
    double level; // hindsight, from the round before
    double sd;
    double shown;

    Entry(Game game, boolean black, long day) {
      this.game = game;
      this.black = black;
      this.day = day;
      double g = black ? game.blackLevel : game.whiteLevel;
      int moves = black ? game.blackMoves : game.whiteMoves;
      grade = g - at(MOVES, LONGER, moves);
      wide = at(MOVES, WIDER, moves);
    }

    int outcome() {
      return black ? game.outcome : -game.outcome;
    }

    double declared() {
      return black ? game.declaredBlack : game.declaredWhite;
    }
  }

  private static final class Player {
    final List<Entry> games = new ArrayList<>();
    double start;
    double startSd;
    SkillTrack.Point[] points;

    /** How much of the level now comes from the engine, the rest being ranks. */
    double graded;
  }

  private SkillModel() {}

  /** Every player's track, in the order the players first appear. */
  public static Map<String, SkillTrack> fit(Collection<Game> games) {
    List<Game> ordered = new ArrayList<>(games);
    // games without a date come first: whatever they say is old
    ordered.sort(Comparator.comparingLong(Game::day));
    Map<String, Player> players = new LinkedHashMap<>();
    long first = ordered.stream().mapToLong(Game::day).filter(d -> d != NO_DAY).min().orElse(0);
    for (Game g : ordered) {
      long day = g.day == NO_DAY ? first : g.day;
      Entry b = entry(players, g, true, day);
      Entry w = entry(players, g, false, day);
      if (b != null && w != null) {
        b.other = w;
        w.other = b;
      }
    }
    if (players.isEmpty()) return Map.of();
    double high = high(players.values());
    double engine = ENGINE_SD * Math.sqrt(ENGINE_DOUBT / (ENGINE_DOUBT + ranked(players.values())));
    double sum = 0;
    int count = 0;
    for (Player p : players.values()) {
      for (Entry e : p.games) {
        e.grade -= high * Math.max(0, Math.min(1, (11 - e.grade) / 4));
        sum += e.grade;
        count++;
      }
    }
    double middle = levelOf(sum / count);
    for (Player p : players.values()) {
      double declared = p.games.get(0).declared();
      boolean known = Double.isFinite(declared);
      p.start = known ? declared : middle;
      p.startSd = known ? DECLARED_SD : UNKNOWN_SD;
      double mean = levelOf(p.games.stream().mapToDouble(x -> x.grade).average().orElseThrow());
      double unsure = spread(mean) / slope((mean + p.start) / 2);
      double weight = p.games.size() / (p.games.size() + unsure * unsure / (p.startSd * p.startSd));
      for (Entry x : p.games) {
        x.level = weight * mean + (1 - weight) * p.start;
        x.sd = p.startSd;
      }
    }
    for (int round = 0; round < ROUNDS; round++) {
      for (Player p : players.values()) solve(p);
    }
    Map<String, SkillTrack> tracks = new LinkedHashMap<>();
    for (Map.Entry<String, Player> e : players.entrySet()) {
      Player p = e.getValue();
      tracks.put(e.getKey(), new SkillTrack(Arrays.asList(p.points), common(p, engine * p.graded)));
    }
    return tracks;
  }

  /** How far down the level goes when the engine reads this much higher than thought. */
  private static double common(Player p, double off) {
    double level = p.points[p.points.length - 1].level();
    double grade = reading(level);
    // professionals are read alike by every engine
    return level - levelOf(grade - off * Math.max(0, Math.min(1, (11 - grade) / 4)));
  }

  private static long ranked(Collection<Player> players) {
    return players.stream().filter(p -> p.games.stream().anyMatch(e -> e.declared() < 10)).count();
  }

  /**
   * How much higher than usual the engine behind these grades reads, by the ranks in the records.
   */
  private static double high(Collection<Player> players) {
    double sum = 0;
    int ranked = 0;
    for (Player p : players) {
      double off = 0;
      int n = 0;
      for (Entry e : p.games) {
        double declared = e.declared();
        if (!(declared < 10)) continue; // professionals are measured otherwise
        off += e.grade - reading(declared);
        n++;
      }
      if (n == 0) continue;
      sum += off / n;
      ranked++;
    }
    return sum / (ranked + DOUBT);
  }

  private static Entry entry(Map<String, Player> players, Game g, boolean black, long day) {
    String id = black ? g.black : g.white;
    double grade = black ? g.blackLevel : g.whiteLevel;
    if (id == null || id.isEmpty() || !Double.isFinite(grade)) return null;
    Entry e = new Entry(g, black, day);
    players.computeIfAbsent(id, k -> new Player()).games.add(e);
    return e;
  }

  /** One player's levels, with every other player's as they stand. */
  private static void solve(Player p) {
    int n = p.games.size();
    double[] before = new double[n];
    double[] beforeVar = new double[n];
    double[] after = new double[n];
    double[] afterVar = new double[n];
    double m = p.start;
    double v = p.startSd * p.startSd;
    int heard = 0;
    double graded = 0;
    for (int i = 0; i < n; i++) {
      Entry e = p.games.get(i);
      if (i > 0) {
        double ranks = at(CLIMBS, RANKS, e.level);
        v += ranks * ranks / 182 * (e.day - p.games.get(i - 1).day);
      }
      before[i] = m;
      beforeVar[i] = v;
      double declared = e.declared();
      if (Double.isFinite(declared)
          && (declared != p.games.get(heard).declared() || i >= heard + AGAIN)) {
        // a new rank on the server is news, and so is one that has held
        double gain = v / (v + SERVER_SD * SERVER_SD);
        m += gain * (declared - m);
        v *= 1 - gain;
        graded *= 1 - gain;
        heard = i;
      }
      double seen = e.grade;
      double noise = spread(e.level) * e.wide;
      noise *= noise;
      Entry o = e.other;
      if (o != null) {
        double ratio = spread(e.level) / spread(o.level);
        seen -= SHARED * ratio * (o.grade - reading(o.level));
        double unsure = SHARED * ratio * slope(o.level) * o.sd;
        noise = noise * (1 - SHARED * SHARED) + unsure * unsure;
      }
      double above = seen - reading(e.level);
      e.shown = e.level + above;
      noise *= (TAIL + above * above / noise) / (TAIL + 1);
      // the grade as a level: near the level a rank moves it by the slope there
      double slope = slope(e.level);
      noise /= slope * slope;
      double gain = v / (v + noise);
      m += gain * (e.level + above / slope - m);
      v *= 1 - gain;
      graded += gain * (1 - graded);
      if (o != null && e.outcome() != 0) {
        double win = 1 / (1 + Math.exp(-RESULT_SLOPE * (e.level - o.level)));
        win = Math.max(0.05, Math.min(0.95, win));
        double info = RESULT_SLOPE * RESULT_SLOPE * win * (1 - win);
        double wants = e.level + ((e.outcome() > 0 ? 1 : 0) - win) * RESULT_SLOPE / info;
        double g = v / (v + 1 / info + o.sd * o.sd);
        m += g * (wants - m);
        v *= 1 - g;
        // the opponent's level comes from the same engine, so a result says nothing about it
        graded += g * (1 - graded);
      }
      after[i] = m;
      afterVar[i] = v;
    }
    p.graded = graded;
    double hind = after[n - 1];
    double hindVar = afterVar[n - 1];
    p.points = new SkillTrack.Point[n];
    for (int i = n - 1; i >= 0; i--) {
      if (i < n - 1) {
        double back = afterVar[i] / beforeVar[i + 1];
        hind = after[i] + back * (hind - before[i + 1]);
        hindVar = afterVar[i] + back * back * (hindVar - beforeVar[i + 1]);
      }
      Entry e = p.games.get(i);
      e.level = hind;
      e.sd = Math.sqrt(hindVar);
      p.points[i] =
          new SkillTrack.Point(
              e.game.id,
              e.game.day,
              before[i],
              after[i],
              Math.sqrt(afterVar[i]),
              hind,
              e.sd,
              e.shown);
    }
  }

  /** The grade that players of {@code level} get on average. */
  static double reading(double level) {
    return at(STEPS, READS, level);
  }

  /** The level of players who get {@code grade} on average. */
  static double levelOf(double grade) {
    return at(READS, STEPS, grade);
  }

  /** How much a rank moves the grade around {@code level}; beyond both ends still a little. */
  private static double slope(double level) {
    return Math.max(0.05, reading(level + 0.5) - reading(level - 0.5));
  }

  /** The spread of one game's grade for a player of {@code level}. */
  public static double spread(double level) {
    return at(LEVELS, SPREADS, level);
  }

  /** Straight lines between the points, flat beyond both ends. */
  private static double at(double[] x, double[] y, double v) {
    if (!(v > x[0])) return y[0];
    for (int i = 1; i < x.length; i++) {
      if (v < x[i]) return y[i - 1] + (y[i] - y[i - 1]) * (v - x[i - 1]) / (x[i] - x[i - 1]);
    }
    return y[y.length - 1];
  }

  /**
   * The rank a record gives a player on the level scale, or NaN when it names none. A rank goes
   * from one whole number to the next: a 3 dan is anybody from 3 to 4 and most likely in the
   * middle, a 1 kyu is from 0 to 1, professionals start at 10.
   */
  public static double declared(String rank) {
    if (rank == null) return Double.NaN;
    String r = rank.trim().toLowerCase(java.util.Locale.ROOT);
    if (r.isEmpty()) return Double.NaN;
    if (r.contains("p") || r.contains("职业") || r.contains("職業") || r.contains("프로")) return 10.5;
    int number = number(r);
    if (number <= 0) return Double.NaN;
    if (r.contains("k") || r.contains("级") || r.contains("級") || r.contains("급")) {
      return 1.5 - Math.min(number, 30);
    }
    if (r.contains("d") || r.contains("段") || r.contains("단")) return Math.min(number, 9) + 0.5;
    return Double.NaN;
  }

  private static final Map<Character, Integer> CJK = digits();

  private static Map<Character, Integer> digits() {
    Map<Character, Integer> m = new HashMap<>();
    String all = "初一二三四五六七八九十";
    m.put('初', 1);
    for (int i = 1; i < all.length(); i++) m.put(all.charAt(i), i);
    return m;
  }

  private static int number(String r) {
    int n = 0;
    boolean any = false;
    for (int i = 0; i < r.length(); i++) {
      char c = r.charAt(i);
      if (c >= '0' && c <= '9') {
        n = Math.min(999, n * 10 + c - '0');
        any = true;
      } else if (any) {
        break;
      } else if (CJK.containsKey(c)) {
        return CJK.get(c);
      }
    }
    return any ? n : -1;
  }
}
