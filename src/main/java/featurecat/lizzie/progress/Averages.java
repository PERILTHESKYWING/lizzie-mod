package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameStory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * The player's averages, split the ways a player asks about: colour, stage of the game, strength of
 * the opponent, and what becomes of won and of lost positions. Every group says how many games it
 * stands on and how far its average can be off, so a difference that is only luck is not drawn as
 * one.
 */
public final class Averages {
  /** Games a group needs before it is shown at all. */
  public static final int ENOUGH = 5;

  /** A position is won, or lost, from this win rate on. */
  static final double DECIDED = 0.90;

  /** What a set of groups is about. */
  public enum Split {
    COLOUR,
    STAGE,
    OPPONENT,
    LEAD
  }

  /** The groups of all splits. */
  public enum Group {
    BLACK,
    WHITE,
    OPENING,
    MIDDLE,
    ENDGAME,
    WEAKER,
    EVEN,
    STRONGER,
    /** Won positions that were won in the end. */
    HELD,
    /** Lost positions that were won in the end. */
    SAVED;

    public String key() {
      return "Progress.group." + name().toLowerCase(java.util.Locale.ROOT);
    }
  }

  /**
   * One bar.
   *
   * @param value the average: a level, for {@link Split#STAGE} the points lost per move, for {@link
   *     Split#LEAD} the share of such games that were won
   * @param error the average's standard error
   */
  public record Bar(Group group, double value, double error, int games) {
    public boolean enough() {
      return games >= ENOUGH;
    }

    /** How sure it is that two groups differ: the difference in standard errors. */
    public double apart(Bar other) {
      double e = Math.hypot(error, other.error);
      return e > 0 ? (value - other.value) / e : 0;
    }
  }

  /** One player's side of a game, as far as the averages ask. */
  record Side(boolean black, int outcome, GameStory story) {}

  private Averages() {}

  /** The player's games since {@code from} (null for all). */
  public static List<MyGame> since(List<MyGame> games, LocalDate from) {
    if (from == null) return games;
    List<MyGame> in = new ArrayList<>();
    for (MyGame g : games) if (g.day() != null && !g.day().isBefore(from)) in.add(g);
    return in;
  }

  public static List<Bar> of(Split split, List<MyGame> games) {
    return switch (split) {
      case COLOUR ->
          List.of(
              level(Group.BLACK, games, MyGame::black), level(Group.WHITE, games, g -> !g.black()));
      case OPPONENT ->
          List.of(
              level(Group.WEAKER, games, g -> gap(g) < -0.75),
              level(Group.EVEN, games, g -> Math.abs(gap(g)) <= 0.75),
              level(Group.STRONGER, games, g -> gap(g) > 0.75));
      case STAGE, LEAD -> {
        List<Side> sides = new ArrayList<>();
        for (MyGame g : games) sides.add(new Side(g.black(), g.outcome(), g.rating().story()));
        yield sides(split, sides);
      }
    };
  }

  /** The splits that only need the course of the games, for the player or for everybody else. */
  static List<Bar> sides(Split split, List<Side> sides) {
    if (split == Split.STAGE) {
      return List.of(
          bar(Group.OPENING, sides, s -> loss(s, 1, GameStory.OPENING)),
          bar(Group.MIDDLE, sides, s -> loss(s, GameStory.OPENING + 1, GameStory.MIDDLE)),
          bar(Group.ENDGAME, sides, s -> loss(s, GameStory.MIDDLE + 1, Integer.MAX_VALUE)));
    }
    return List.of(
        bar(Group.HELD, sides, s -> reached(s) ? win(s) : Double.NaN),
        bar(Group.SAVED, sides, s -> wasLost(s) ? win(s) : Double.NaN));
  }

  private static double win(Side s) {
    return s.outcome > 0 ? 1 : s.outcome < 0 ? 0 : Double.NaN;
  }

  /** Whether the player had a won position. */
  private static boolean reached(Side s) {
    return s.story != null && s.story.lowest(!s.black) <= 1 - DECIDED + 1e-9;
  }

  private static boolean wasLost(Side s) {
    return s.story != null && s.story.lowest(s.black) <= 1 - DECIDED + 1e-9;
  }

  private static double loss(Side s, int from, int to) {
    return s.story == null ? Double.NaN : s.story.averageLoss(s.black, true, from, to);
  }

  private static double gap(MyGame g) {
    return g.opponentLevel() - g.before();
  }

  private static Bar level(Group group, List<MyGame> games, Predicate<MyGame> in) {
    List<MyGame> chosen = new ArrayList<>();
    for (MyGame g : games) if (in.test(g)) chosen.add(g);
    return bar(group, chosen, MyGame::shown);
  }

  private static <T> Bar bar(Group group, List<T> games, ToDoubleFunction<T> value) {
    double sum = 0;
    double squares = 0;
    int n = 0;
    for (T g : games) {
      double v = value.applyAsDouble(g);
      if (!Double.isFinite(v)) continue;
      sum += v;
      squares += v * v;
      n++;
    }
    if (n == 0) return new Bar(group, Double.NaN, Double.NaN, 0);
    double mean = sum / n;
    double error = n < 2 ? Double.NaN : Math.sqrt(Math.max(0, squares / n - mean * mean) / (n - 1));
    return new Bar(group, mean, error, n);
  }
}
