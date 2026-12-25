package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameStory;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * What the graphs draw: values that change from game to game, and what each day, week or month
 * held.
 */
public final class Trend {
  /** Points lost per move, in the whole game and in each stage. */
  public enum Loss {
    ALL(1, Integer.MAX_VALUE),
    OPENING(1, GameStory.OPENING),
    MIDDLE(GameStory.OPENING + 1, GameStory.MIDDLE),
    ENDGAME(GameStory.MIDDLE + 1, Integer.MAX_VALUE);

    private final int from;
    private final int to;

    Loss(int from, int to) {
      this.from = from;
      this.to = to;
    }

    double of(MyGame g) {
      GameStory story = g.rating().story();
      return story == null ? Double.NaN : story.averageLoss(g.black(), true, from, to);
    }
  }

  /** Games on each side that a smoothed value listens to about as much as to its own. */
  private static final double NEAR = 4;

  /**
   * One game on a line.
   *
   * @param value what the game itself had
   * @param smooth the same with the games around it, which is what the line runs through
   */
  public record Dot(LocalDate day, int gameId, double value, double smooth) {}

  /**
   * One bar.
   *
   * @param from its first day, {@code to} its last
   * @param earned what was earned, nothing before the first day
   */
  public record Bar(
      LocalDate from, LocalDate to, Ledger.Day earned, int won, int lost, int played) {}

  private Trend() {}

  /** A loss over the games that have it and a date, oldest first. */
  public static List<Dot> of(Loss loss, List<MyGame> games) {
    List<MyGame> known = new ArrayList<>();
    List<Double> values = new ArrayList<>();
    for (MyGame g : games) {
      double v = g.day() == null ? Double.NaN : loss.of(g);
      if (Double.isNaN(v)) continue;
      known.add(g);
      values.add(v);
    }
    List<Dot> dots = new ArrayList<>();
    int reach = (int) Math.ceil(3 * NEAR);
    for (int i = 0; i < known.size(); i++) {
      double sum = 0;
      double weights = 0;
      for (int k = Math.max(0, i - reach); k <= Math.min(known.size() - 1, i + reach); k++) {
        double w = Math.exp(-0.5 * (k - i) * (k - i) / (NEAR * NEAR));
        sum += w * values.get(k);
        weights += w;
      }
      dots.add(new Dot(known.get(i).day(), known.get(i).id(), values.get(i), sum / weights));
    }
    return dots;
  }

  /**
   * Which way a loss went between the first and the second half of the games.
   *
   * @return 1 for better (less was lost), -1 for worse, 0 when it may be luck
   */
  public static int turn(List<Dot> dots) {
    int half = dots.size() / 2;
    if (half < ThenNow.LEAST) return 0;
    double[] then = mean(dots.subList(0, half));
    double[] now = mean(dots.subList(dots.size() - half, dots.size()));
    double error = Math.hypot(then[1], now[1]);
    double by = then[0] - now[0];
    return Math.abs(by) < 1.8 * error || by == 0 ? 0 : by > 0 ? 1 : -1;
  }

  /** The mean of the values and its standard error. */
  private static double[] mean(List<Dot> dots) {
    double mean = dots.stream().mapToDouble(Dot::value).average().orElse(0);
    double squares = dots.stream().mapToDouble(d -> Math.pow(d.value() - mean, 2)).sum();
    return new double[] {mean, Math.sqrt(squares / (dots.size() - 1.0) / dots.size())};
  }

  /** The span whose bars fill a stretch of time without crowding it. */
  public static Records.Span span(LocalDate from, LocalDate to) {
    long days = ChronoUnit.DAYS.between(from, to);
    return days <= 45 ? Records.Span.DAY : days <= 280 ? Records.Span.WEEK : Records.Span.MONTH;
  }

  /** A bar for every span between two days, empty ones included. */
  public static List<Bar> bars(Ledger ledger, List<MyGame> games, LocalDate from, LocalDate to) {
    Records.Span span = span(from, to);
    List<Bar> bars = new ArrayList<>();
    for (LocalDate d = span.start(from); !d.isAfter(to); d = span.end(d).plusDays(1)) {
      LocalDate end = span.end(d);
      int won = 0;
      int lost = 0;
      int played = 0;
      for (MyGame g : games) {
        if (g.day() == null || g.day().isBefore(d) || g.day().isAfter(end)) continue;
        played++;
        if (g.won()) won++;
        else if (g.outcome() < 0) lost++;
      }
      bars.add(new Bar(d, end, ledger.between(d, end), won, lost, played));
    }
    return bars;
  }
}
