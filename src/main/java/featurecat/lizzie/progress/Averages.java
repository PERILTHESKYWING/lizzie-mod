package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameStory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * The player's averages, split the ways a player asks about: colour, stage of the game, strength of
 * the opponent, won and lost games. Every group says how many games it stands on and how far its
 * average can be off, so a difference that is only luck is not drawn as one.
 */
public final class Averages {
  /** Games a group needs before it is shown at all. */
  public static final int ENOUGH = 5;

  /** What a set of groups is about. */
  public enum Split {
    COLOUR,
    STAGE,
    OPPONENT,
    RESULT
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
    WON,
    LOST;

    public String key() {
      return "Progress.group." + name().toLowerCase(java.util.Locale.ROOT);
    }
  }

  /**
   * One bar.
   *
   * @param value the average: a level, or for {@link Split#STAGE} the points lost per move
   * @param error the average's standard error
   */
  public record Bar(Group group, double value, double error, int games) {
    public boolean enough() {
      return games >= ENOUGH;
    }
  }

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
              level(Group.BLACK, games, g -> g.black()),
              level(Group.WHITE, games, g -> !g.black()));
      case STAGE ->
          List.of(
              loss(Group.OPENING, games, 1, GameStory.OPENING),
              loss(Group.MIDDLE, games, GameStory.OPENING + 1, GameStory.MIDDLE),
              loss(Group.ENDGAME, games, GameStory.MIDDLE + 1, Integer.MAX_VALUE));
      case OPPONENT ->
          List.of(
              level(Group.WEAKER, games, g -> gap(g) < -0.75),
              level(Group.EVEN, games, g -> Math.abs(gap(g)) <= 0.75),
              level(Group.STRONGER, games, g -> gap(g) > 0.75));
      case RESULT ->
          List.of(
              level(Group.WON, games, MyGame::won), level(Group.LOST, games, g -> g.outcome() < 0));
    };
  }

  private static double gap(MyGame g) {
    return g.opponentLevel() - g.before();
  }

  private static Bar level(
      Group group, List<MyGame> games, java.util.function.Predicate<MyGame> in) {
    List<MyGame> chosen = new ArrayList<>();
    for (MyGame g : games) if (in.test(g)) chosen.add(g);
    return bar(group, chosen, MyGame::shown);
  }

  private static Bar loss(Group group, List<MyGame> games, int from, int to) {
    return bar(
        group,
        games,
        g -> {
          GameStory s = g.rating().story();
          return s == null ? Double.NaN : s.averageLoss(g.black(), true, from, to);
        });
  }

  private static Bar bar(Group group, List<MyGame> games, ToDoubleFunction<MyGame> value) {
    double sum = 0;
    double squares = 0;
    int n = 0;
    for (MyGame g : games) {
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
