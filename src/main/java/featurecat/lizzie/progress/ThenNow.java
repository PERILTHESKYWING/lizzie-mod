package featurecat.lizzie.progress;

import featurecat.lizzie.rating.SkillTrack;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * The player today beside the player of some time ago, over as many games on both sides.
 *
 * @param then the last day of the earlier games
 * @param games games on each side
 */
public record ThenNow(LocalDate then, int games, List<Row> rows) {
  /** Games on each side, and the fewest that are compared. */
  static final int GAMES = 20;

  static final int LEAST = 5;

  public enum Measure {
    LEVEL,
    OPENING,
    MIDDLE,
    ENDGAME,
    WON;

    /** Whether less is better. */
    public boolean isLoss() {
      return this == OPENING || this == MIDDLE || this == ENDGAME;
    }

    public String key() {
      return "Progress.then." + name().toLowerCase(java.util.Locale.ROOT);
    }
  }

  /**
   * One measure.
   *
   * @param certain whether the difference is more than luck explains
   */
  public record Row(Measure measure, double then, double now, boolean certain) {
    /** Whether the player got better at it. */
    public boolean better() {
      return measure.isLoss() ? now < then : now > then;
    }
  }

  public ThenNow {
    rows = List.copyOf(rows);
  }

  /** Whether the two are far enough apart in time to be two people. */
  static final int DAYS = 21;

  /**
   * @param ago the day to look back to; with no games before it, the player's first games are taken
   * @return null when there are too few games for two sides
   */
  public static ThenNow of(List<MyGame> all, SkillTrack track, LocalDate ago) {
    List<MyGame> games = new ArrayList<>();
    for (MyGame g : all) if (g.day() != null) games.add(g);
    int most = Math.min(GAMES, games.size() / 2);
    if (most < LEAST) return null;
    int end = 0;
    while (end < games.size() && !games.get(end).day().isAfter(ago)) end++;
    int n = most;
    if (end < LEAST) end = n;
    else n = Math.min(n, end);
    end = Math.min(end, games.size() - n);
    List<MyGame> then = games.subList(end - n, end);
    List<MyGame> now = games.subList(games.size() - n, games.size());
    LocalDate day = then.get(n - 1).day();
    if (day.plusDays(DAYS).isAfter(now.get(n - 1).day())) return null;
    List<Row> rows = new ArrayList<>();
    SkillTrack.Point was = track.on(day.toEpochDay());
    SkillTrack.Point is = track.last();
    if (was != null) {
      double sd = Math.hypot(was.hindsightSd(), is.sd());
      double by = is.level() - was.hindsight();
      rows.add(new Row(Measure.LEVEL, was.hindsight(), is.level(), Math.abs(by) >= 1.5 * sd * 0.7));
    }
    row(rows, Measure.OPENING, then, now, Trend.Loss.OPENING::of);
    row(rows, Measure.MIDDLE, then, now, Trend.Loss.MIDDLE::of);
    row(rows, Measure.ENDGAME, then, now, Trend.Loss.ENDGAME::of);
    row(rows, Measure.WON, then, now, g -> g.outcome() == 0 ? Double.NaN : g.won() ? 1 : 0);
    return new ThenNow(day, n, rows);
  }

  private static void row(
      List<Row> rows,
      Measure measure,
      List<MyGame> then,
      List<MyGame> now,
      ToDoubleFunction<MyGame> value) {
    double[] a = mean(then, value);
    double[] b = mean(now, value);
    if (a[2] < LEAST || b[2] < LEAST) return;
    double e = Math.hypot(a[1], b[1]);
    rows.add(new Row(measure, a[0], b[0], e > 0 && Math.abs(a[0] - b[0]) / e >= 1.8));
  }

  /** Mean, its standard error, and the number of games. */
  private static double[] mean(List<MyGame> games, ToDoubleFunction<MyGame> value) {
    double sum = 0;
    double squares = 0;
    int n = 0;
    for (MyGame g : games) {
      double v = value.applyAsDouble(g);
      if (Double.isNaN(v)) continue;
      sum += v;
      squares += v * v;
      n++;
    }
    if (n < 2) return new double[] {Double.NaN, Double.NaN, n};
    double mean = sum / n;
    return new double[] {mean, Math.sqrt(Math.max(0, squares / n - mean * mean) / (n - 1)), n};
  }
}
