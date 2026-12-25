package featurecat.lizzie.progress;

import featurecat.lizzie.rating.SkillModel;

/**
 * Points for one game. They come from the level estimate: a game at the player's own level is worth
 * {@link #EVEN}, a better one more, a worse one less, and a win adds {@link #WIN}. So a 2 kyu and a
 * 9 dan earn the same for playing equally well by their own measure. Training earns by {@link
 * Training#points}.
 */
public final class Points {
  public static final int EVEN = 1500;
  public static final int LEAST = 300;
  public static final int MOST = 3500;
  public static final int WIN = 500;

  /** Points come in steps of this, so that nobody reads an accuracy into them. */
  private static final int STEP = 10;

  private Points() {}

  /**
   * @param shown the level shown in the game
   * @param expected the player's level before it
   */
  public static int of(double shown, double expected, int outcome) {
    double step = (shown - expected) / SkillModel.spread(expected);
    double points = Math.max(LEAST, Math.min(MOST, EVEN + 1000 * step));
    return (int) Math.round(points / STEP) * STEP + (outcome > 0 ? WIN : 0);
  }
}
