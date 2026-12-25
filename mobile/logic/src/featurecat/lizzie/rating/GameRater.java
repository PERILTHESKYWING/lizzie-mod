package featurecat.lizzie.rating;

import featurecat.lizzie.analysis.PlayerStrengthEstimator;

/**
 * The part of the desktop's {@code GameRater} that the phone needs: what its model was made for.
 */
public final class GameRater {
  /** Moves of a game the model judges (it was fitted on the first 210 moves of each game). */
  public static final int MAX_MOVES = 210;

  /** Shorter games say too little about either player. */
  public static final int MIN_MOVES = 50;

  public static final PlayerStrengthEstimator.StrengthModel MODEL =
      PlayerStrengthEstimator.StrengthModel.XGBOOST20TUN;

  private GameRater() {}
}
