package featurecat.lizzie.progress;

import java.util.Locale;

/**
 * The achievements. Each counts something the player does, or a best they reach, from the first day
 * on, and has four steps: the first makes the badge theirs, the other three each add a star. The
 * last star is meant to take months or years. Their pictures lie on the pin sheet in this order.
 */
public enum Feat {
  // training
  PUZZLES(Group.TRAINING, 1, 10, 100, 1_000, 5_000),
  /** Puzzles right one after another. */
  PUZZLE_ROW(Group.TRAINING, 1, 3, 5, 8, 12),
  /** Ranks the puzzle rating has climbed. */
  PUZZLE_CLIMB(Group.TRAINING, 2, 1, 2, 4, 6),
  /** The best run of three minutes. */
  RUSH(Group.TRAINING, 1, 5, 10, 15, 20),
  /** The longest line kept in mind. */
  READ(Group.TRAINING, 1, 4, 7, 10, 14),
  /** Lines kept in mind. */
  READS(Group.TRAINING, 1, 10, 100, 500, 2_000),
  JUDGE(Group.TRAINING, 1, 10, 100, 500, 2_000),
  GUESS(Group.TRAINING, 1, 10, 100, 1_000, 5_000),
  GRILL(Group.TRAINING, 1, 5, 50, 250, 1_000),
  BACK(Group.TRAINING, 2, 5, 50, 250, 1_000),
  GHOST(Group.TRAINING, 1, 1, 5, 20, 50),

  // games
  PLAYED(Group.GAMES, 2, 10, 100, 500, 2_000),
  WINS(Group.GAMES, 2, 5, 50, 250, 1_000),
  WIN_ROW(Group.GAMES, 1, 3, 5, 8, 12),
  STRONGER(Group.GAMES, 1, 1, 10, 50, 200),
  DRAGON(Group.GAMES, 1, 1, 5, 20, 50),
  REVENGE(Group.GAMES, 1, 1, 10, 50, 200),
  COMEBACK(Group.GAMES, 1, 1, 10, 50, 100),
  HALF_POINT(Group.GAMES, 1, 1, 5, 15, 40),
  WIRE(Group.GAMES, 1, 1, 10, 50, 200),
  CLEAN(Group.GAMES, 1, 1, 10, 50, 200),
  ENDGAME(Group.GAMES, 1, 1, 10, 50, 200),
  COUNTED(Group.GAMES, 1, 5, 50, 250, 1_000),
  MARATHON(Group.GAMES, 1, 1, 5, 25, 100),
  /** Games against one and the same opponent. */
  RIVAL(Group.GAMES, 1, 5, 20, 50, 100),

  // getting stronger
  /** Ranks climbed since the first day. */
  CLIMB(Group.LEVEL, 4, 1, 2, 3, 5),
  /** Months that made the player stronger for sure. */
  MONTH_UP(Group.LEVEL, 2, 1, 3, 6, 12),
  /** Games two ranks above the player's own level. */
  ABOVE(Group.LEVEL, 1, 1, 10, 50, 200),

  // keeping at it
  DAYS_ROW(Group.HABIT, 2, 7, 30, 100, 365),
  WEEKS(Group.HABIT, 1, 1, 5, 25, 100),
  MONTHS(Group.HABIT, 2, 1, 6, 12, 36),
  DAYS(Group.HABIT, 2, 10, 100, 365, 1_000),
  /** The best day, in thousands of points. */
  BIG_DAY(Group.HABIT, 1, 3, 6, 12, 20),
  /** Days with four kinds of training or games. */
  ALL_ROUND(Group.HABIT, 1, 1, 10, 50, 200),

  // not told about until they happen
  NEW_YEAR(Group.HIDDEN, 1, 1, 2, 3, 5),
  JIGO(Group.HIDDEN, 1, 1, 2, 3, 5);

  public enum Group {
    TRAINING,
    GAMES,
    LEVEL,
    HABIT,
    HIDDEN
  }

  /** Steps of an achievement: one for the badge, three for its stars. */
  public static final int STEPS = 4;

  private static final int[] BONUS = {500, 2_000, 10_000, 50_000};

  public final Group group;
  private final int weight;
  private final int[] steps;

  Feat(Group group, int weight, int... steps) {
    this.group = group;
    this.weight = weight;
    this.steps = steps;
  }

  /** What the step asks for, counted from 0. */
  public int need(int step) {
    return steps[step];
  }

  /** The points the step brings. */
  public int bonus(int step) {
    return BONUS[step] * weight;
  }

  /** How many steps {@code have} reaches. */
  public int reached(int have) {
    int n = 0;
    while (n < STEPS && have >= steps[n]) n++;
    return n;
  }

  public boolean hidden() {
    return group == Group.HIDDEN;
  }

  public String key() {
    return "Progress.feat." + name().toLowerCase(Locale.ROOT);
  }
}
