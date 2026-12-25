package featurecat.lizzie.rating;

import java.util.List;

/**
 * One player's level over time as {@link SkillModel} works it out: a point per game, oldest first.
 *
 * @param common how far all the levels together can be off because it is not known how high the
 *     engine reads; more games do not help against it, ranks in the records do. It says nothing
 *     about whether the player got better.
 */
public record SkillTrack(List<Point> points, double common) {
  /**
   * The level around one game.
   *
   * @param gameId the game
   * @param day its date as an epoch day, or {@link SkillModel#NO_DAY} when the record has none
   * @param before what was known before the game: the level the player was expected to show
   * @param level the level with this game counted, from it and the games before it
   * @param sd how unsure {@code level} is (one standard deviation)
   * @param hindsight the best estimate for this date from every game, later ones included
   * @param hindsightSd how unsure {@code hindsight} is
   * @param shown the level this game was played at, with the game's own character taken out
   */
  public record Point(
      int gameId,
      long day,
      double before,
      double level,
      double sd,
      double hindsight,
      double hindsightSd,
      double shown) {}

  public SkillTrack {
    points = List.copyOf(points);
  }

  public Point last() {
    return points.get(points.size() - 1);
  }

  /** The level now. */
  public double level() {
    return last().level();
  }

  public double sd() {
    return last().sd();
  }

  /** How far the level can be off, what is off for the whole library included. */
  public double unsure() {
    return Math.hypot(sd(), common);
  }

  /** The level on {@code day}: after the last game up to it, or NaN before the first one. */
  public double levelOn(long day) {
    Point p = on(day);
    return p == null ? Double.NaN : p.level();
  }

  /** The point after the last game up to {@code day}, or null. */
  public Point on(long day) {
    Point found = null;
    for (Point p : points) {
      if (p.day() != SkillModel.NO_DAY && p.day() > day) break;
      found = p;
    }
    return found;
  }
}
