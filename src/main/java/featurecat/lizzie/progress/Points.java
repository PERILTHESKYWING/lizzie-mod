package featurecat.lizzie.progress;

import featurecat.lizzie.rating.SkillModel;

/**
 * League points for one game. They come from the level estimate, not from how much someone plays: a
 * game at the player's own level is worth {@link #EVEN}, a better one more, a worse one less, and a
 * win adds {@link #WIN}. So a 2 kyu and a 9 dan earn the same for playing equally well by their own
 * measure.
 */
public final class Points {
  public static final int EVEN = 10;
  public static final int LEAST = 2;
  public static final int MOST = 26;
  public static final int WIN = 4;

  private Points() {}

  /**
   * @param shown the level shown in the game
   * @param expected the player's level before it
   */
  public static int of(double shown, double expected, int outcome) {
    double step = (shown - expected) / SkillModel.spread(expected);
    long points = Math.round(EVEN + 8 * step);
    return (int) Math.max(LEAST, Math.min(MOST, points)) + (outcome > 0 ? WIN : 0);
  }
}
