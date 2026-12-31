package featurecat.lizzie.house;

/**
 * The houses players belong to by the way they play, after the banner with Sun Tzu's words: swift
 * as the wind, calm as the forest, fierce as fire, still as the mountain.
 */
public enum House {
  /** Leaves early and plays somewhere else. */
  WIND,
  /** Builds high: star points, the fourth line, the outside. */
  FOREST,
  /** Stays where the stones are and fights. */
  FIRE,
  /** Builds low: the third line, corners, territory first. */
  MOUNTAIN;

  /**
   * The house in a direction.
   *
   * @param reach how much further than usual somebody goes, in the usual difference between players
   * @param height how much higher than usual they build, likewise
   */
  public static House at(double reach, double height) {
    if (Math.abs(reach) > Math.abs(height)) return reach > 0 ? WIND : FIRE;
    return height > 0 ? FOREST : MOUNTAIN;
  }
}
