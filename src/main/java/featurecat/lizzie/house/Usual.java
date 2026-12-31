package featurecat.lizzie.house;

/**
 * What is usual at a level, and how far players of that level are from one another.
 *
 * <p>The stronger players are, the further they go from the last stones: without this a rank would
 * be taken for a style. Measured on 27,000 Fox games of 170 players from 10 kyu to professionals.
 */
record Usual(double reach, double height, double reachSpread, double heightSpread) {
  /** Where professionals begin in SkillModel; stronger ones play no differently here. */
  static final double PROFESSIONAL = 10.5;

  // Levels as in SkillModel: 10 kyu, 5 kyu, 1 kyu to 1 dan, 5 dan, 9 dan, professionals.
  private static final double[] LEVELS = {-8.5, -4, 1, 5.5, 9.5, PROFESSIONAL};
  private static final double[] REACH = {-0.94, -0.86, -0.73, -0.675, -0.56, -0.445};
  private static final double[] HEIGHT = {-0.14, -0.13, -0.23, -0.21, -0.25, -0.255};
  private static final double[] REACH_SPREAD = {0.10, 0.10, 0.05, 0.055, 0.045, 0.033};
  private static final double[] HEIGHT_SPREAD = {0.16, 0.16, 0.07, 0.14, 0.11, 0.065};

  static Usual at(double level) {
    return new Usual(
        between(REACH, level),
        between(HEIGHT, level),
        between(REACH_SPREAD, level),
        between(HEIGHT_SPREAD, level));
  }

  private static double between(double[] values, double level) {
    int last = LEVELS.length - 1;
    if (level <= LEVELS[0]) return values[0];
    for (int i = 1; i <= last; i++) {
      if (level > LEVELS[i]) continue;
      double part = (level - LEVELS[i - 1]) / (LEVELS[i] - LEVELS[i - 1]);
      return values[i - 1] + part * (values[i] - values[i - 1]);
    }
    return values[last];
  }
}
