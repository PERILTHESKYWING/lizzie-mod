package featurecat.lizzie.gui;

import java.util.ArrayList;
import java.util.List;

/**
 * How many number rows a candidate disc can hold and stay readable. Three rows on a small board
 * shrink the score to a few pixels; below {@link #THREE_ROWS_MIN_SQUARE} pixels per square the
 * candidate keeps two rows, and below {@link #TWO_ROWS_MIN_SQUARE} one, so the numbers that remain
 * stay legible. The side table always lists every number.
 */
final class CandidateLabels {
  static final int WINRATE = 0;
  static final int VISITS = 1;
  static final int SCORE = 2;

  /** Smallest square (pixels) where three rows stay about 8 px high or more. */
  static final int THREE_ROWS_MIN_SQUARE = 34;

  /** Smallest square (pixels) where two rows stay about 8 px high or more. */
  static final int TWO_ROWS_MIN_SQUARE = 23;

  private CandidateLabels() {}

  /** The rows a square this wide can hold. */
  static int maxRows(int squareWidth) {
    if (squareWidth >= THREE_ROWS_MIN_SQUARE) return 3;
    return squareWidth >= TWO_ROWS_MIN_SQUARE ? 2 : 1;
  }

  /**
   * The fields to draw, in the user's row order: when there are too many for the square, visits go
   * first and then the score, so the win rate stays the longest.
   */
  static List<Integer> fitToSquare(List<Integer> fields, int squareWidth) {
    int rows = maxRows(squareWidth);
    if (fields.size() <= rows) return fields;
    List<Integer> kept = new ArrayList<>(fields);
    for (int drop : new int[] {VISITS, SCORE, WINRATE}) {
      if (kept.size() > rows) kept.remove(Integer.valueOf(drop));
    }
    return kept;
  }
}
