package featurecat.lizzie.training;

/**
 * How far an opponent reads before it plays a move that people of its rank would play, as a lambda
 * for each part of the game: some players know their openings and lose the endgame, and an opponent
 * that is as strong as they are does the same.
 */
public record Reading(double opening, double middle, double endgame) {
  /** The last moves of the opening and of the middle game, counted from 1. */
  public static final int OPENING_ENDS = 50;

  public static final int MIDDLE_ENDS = 150;

  public static final double LEAST = 0.01;
  public static final double MOST = 20.0;

  public Reading {
    opening = held(opening);
    middle = held(middle);
    endgame = held(endgame);
  }

  private static double held(double lambda) {
    return Math.max(LEAST, Math.min(MOST, lambda));
  }

  /** The same all the way through. */
  public static Reading even(double lambda) {
    return new Reading(lambda, lambda, lambda);
  }

  boolean isEven() {
    return opening == middle && middle == endgame;
  }

  /** The lambda for the move with this number. */
  public double at(int move) {
    return move <= OPENING_ENDS ? opening : move <= MIDDLE_ENDS ? middle : endgame;
  }

  /** The lambda between the three. */
  public double usual() {
    if (isEven()) return opening;
    return Math.cbrt(opening * middle * endgame);
  }
}
