package featurecat.lizzie.house;

import featurecat.lizzie.rating.SkillModel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the house of everybody in a library from the bare moves of their games.
 *
 * <p>A player's newest games decide: two hundred games of a professional and the next two hundred
 * agree, but five years later many of them play in another way. What is in fashion changes as well,
 * so players are measured against what others in the library did in the same years.
 */
public final class HouseSorter {
  /** With fewer games there is no house yet. */
  public static final int FEWEST = 20;

  /** The day of a game whose record has no date. */
  public static final long NO_DAY = SkillModel.NO_DAY;

  /** The games that say how somebody plays now. */
  public static final int NEWEST = 200;

  /** The games that make a step of somebody's way. */
  static final int STEP = 100;

  /** Sides of other games it takes to believe half of what they say about a fashion. */
  private static final double FASHION = 300;

  private static final double DAYS = 365.25;

  /**
   * A game of the library.
   *
   * @param day the epoch day, or {@link #NO_DAY}
   */
  public record Game(int id, long day, Side black, Side white) {
    private Side of(String id) {
      return black.id().equals(id) ? black : white;
    }
  }

  /**
   * One side of a game.
   *
   * @param id the player's, "" for nobody
   * @param level how strong they were then: what is usual depends on it, and somebody who got
   *     better since was no other player before. NaN when nobody knows
   * @param unsure how far that can be off
   */
  public record Side(String id, Manner manner, double level, double unsure) {
    private boolean counts() {
      return !id.isEmpty() && !Double.isNaN(level);
    }
  }

  /** What was left over beside the usual in a year. */
  private static final class Year {
    private int sides;
    private double reach;
    private double height;

    void add(Side side) {
      if (!side.counts()) return;
      Usual usual = Usual.at(side.level());
      sides++;
      reach += side.manner().reach() - usual.reach();
      height += side.manner().height() - usual.height();
    }
  }

  private final Map<Long, Year> years = new HashMap<>();
  private final Map<String, List<Game>> played = new HashMap<>();

  private HouseSorter(List<Game> games) {
    for (Game g : games) {
      if (g.black().id().equals(g.white().id())) continue;
      count(years, g);
      for (Side side : List.of(g.black(), g.white())) {
        if (side.counts()) played.computeIfAbsent(side.id(), k -> new ArrayList<>()).add(g);
      }
    }
  }

  /** Sorts everybody who has enough games in which their level is known. */
  public static Map<String, Sorting> sort(List<Game> games) {
    HouseSorter sorter = new HouseSorter(games);
    Map<String, Sorting> sorted = new HashMap<>();
    for (String id : sorter.played.keySet()) {
      Sorting s = sorter.sort(id);
      if (s != null) sorted.put(id, s);
    }
    return sorted;
  }

  private Sorting sort(String id) {
    List<Game> games = played.get(id);
    if (games.size() < FEWEST) return null;
    games.sort(Comparator.comparingLong(Game::day).thenComparingInt(Game::id).reversed());
    Map<Long, Year> own = new HashMap<>();
    for (Game g : games) count(own, g);
    Map<Long, double[]> fashions = new HashMap<>();
    List<double[]> left = new ArrayList<>();
    for (Game g : games) {
      double[] fashion = fashions.computeIfAbsent(year(g), y -> fashion(y, own));
      left.add(left(g.of(id), fashion[0], fashion[1]));
    }
    return sorting(left, way(games, left), unsure(id, games));
  }

  private static Sorting sorting(List<double[]> left, List<Sorting.Stand> way, double unsure) {
    List<double[]> newest = left.subList(0, Math.min(NEWEST, left.size()));
    double[] now = mean(newest);
    double doubt = Math.hypot(now[2], unsure);
    return new Sorting(now[0], now[1], doubt, newest.size(), way, walk(newest));
  }

  /** How far somebody can be off because their level is, which more games do not cure. */
  private static double unsure(String id, List<Game> games) {
    int newest = Math.min(NEWEST, games.size());
    double reach = 0;
    double height = 0;
    for (Game g : games.subList(0, newest)) {
      Side side = g.of(id);
      if (side.unsure() == 0) continue;
      Usual low = Usual.at(side.level() - side.unsure());
      Usual high = Usual.at(side.level() + side.unsure());
      Usual usual = Usual.at(side.level());
      reach += (high.reach() - low.reach()) / 2 / usual.reachSpread() / newest;
      height += (high.height() - low.height()) / 2 / usual.heightSpread() / newest;
    }
    return Math.hypot(reach, height) / Math.sqrt(2);
  }

  /** How the scales swing while game after game is laid on them, the oldest first. */
  private static List<Sorting.Stand> walk(List<double[]> newest) {
    double[] noise = noise(newest);
    List<Sorting.Stand> walk = new ArrayList<>();
    double reach = 0;
    double height = 0;
    int next = 1;
    for (int n = 1; n <= newest.size(); n++) {
      double[] game = newest.get(newest.size() - n);
      reach += game[0];
      height += game[1];
      if (n < next && n < newest.size()) continue;
      walk.add(new Sorting.Stand(reach / (n + noise[0]), height / (n + noise[1]), n));
      next = Math.max(n + 1, (int) Math.round(n * 1.35));
    }
    return walk;
  }

  /** Where they stood before, a hundred games at a time. */
  private static List<Sorting.Stand> way(List<Game> games, List<double[]> left) {
    List<Sorting.Stand> way = new ArrayList<>();
    for (int from = NEWEST; from + STEP <= left.size(); from += STEP) {
      long day = games.get(from + STEP / 2).day();
      if (day == NO_DAY) break;
      double[] then = mean(left.subList(from, from + STEP));
      way.add(0, new Sorting.Stand(then[0], then[1], day));
    }
    return way;
  }

  /** What others did differently from the usual in the years around one, without a player's own. */
  private double[] fashion(long year, Map<Long, Year> own) {
    if (year == NO_DAY) return new double[2];
    double sides = 0;
    double reach = 0;
    double height = 0;
    for (long y = year - 1; y <= year + 1; y++) {
      Year all = years.get(y);
      if (all == null) continue;
      Year mine = own.getOrDefault(y, new Year());
      sides += all.sides - mine.sides;
      reach += all.reach - mine.reach;
      height += all.height - mine.height;
    }
    return new double[] {reach / (sides + FASHION), height / (sides + FASHION)};
  }

  private static void count(Map<Long, Year> into, Game g) {
    Year year = into.computeIfAbsent(year(g), y -> new Year());
    year.add(g.black());
    year.add(g.white());
  }

  private static long year(Game g) {
    return g.day() == NO_DAY ? g.day() : (long) Math.floor(g.day() / DAYS);
  }

  private static double[] left(Side side, double reach, double height) {
    Manner m = side.manner();
    Usual usual = Usual.at(side.level());
    return new double[] {
      (m.reach() - usual.reach() - reach) / usual.reachSpread(),
      (m.height() - usual.height() - height) / usual.heightSpread()
    };
  }

  /**
   * The mean of some games, drawn towards the middle as far as so few games can be luck, and how
   * far it can be off.
   */
  private static double[] mean(List<double[]> games) {
    double[] noise = noise(games);
    double[] mean = new double[3];
    double doubt = 0;
    for (int axis = 0; axis < 2; axis++) {
      double all = games.size() + noise[axis];
      for (double[] g : games) mean[axis] += g[axis] / all;
      doubt += noise[axis] / all;
    }
    mean[2] = Math.sqrt(doubt / 2);
    return mean;
  }

  /** How far one game is from the next, squared, in both directions. */
  private static double[] noise(List<double[]> games) {
    double[] noise = new double[2];
    for (int axis = 0; axis < 2; axis++) {
      double sum = 0;
      double squares = 0;
      for (double[] g : games) {
        sum += g[axis];
        squares += g[axis] * g[axis];
      }
      double mean = sum / games.size();
      noise[axis] = Math.max(0, squares / games.size() - mean * mean);
    }
    return noise;
  }
}
