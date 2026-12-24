package featurecat.lizzie.tsumego;

/** Turns a whole board into a {@link TsumegoPosition}: picks the attacker and the region. */
public final class TsumegoProblems {
  /** Lines added around the stones on sides where a defender stone reaches the edge of them. */
  public static final int MARGIN = 1;

  /**
   * More empty points than this in the region is a whole-board position, not a problem: the exact
   * search never settles one, so it is not worth starting.
   */
  public static final int MAX_EMPTY = 90;

  private TsumegoProblems() {}

  /**
   * Guesses the attacker: the colour whose stones stand further from the board edges on average
   * (the defender's group usually sits on the edge or in the corner, the attacker surrounds it).
   * Returns {@link TsumegoPosition#EMPTY} when one colour has no stones.
   *
   * @param stones {@code width * height} colours, row by row
   */
  public static byte detectAttacker(int width, int height, byte[] stones) {
    long[] sum = new long[3];
    int[] count = new int[3];
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        byte s = stones[y * width + x];
        if (s == TsumegoPosition.BLACK || s == TsumegoPosition.WHITE) {
          int edge = Math.min(Math.min(x, width - 1 - x), Math.min(y, height - 1 - y));
          sum[s] += edge;
          count[s]++;
        }
      }
    }
    if (count[TsumegoPosition.BLACK] == 0 || count[TsumegoPosition.WHITE] == 0) {
      return TsumegoPosition.EMPTY;
    }
    double black = (double) sum[TsumegoPosition.BLACK] / count[TsumegoPosition.BLACK];
    double white = (double) sum[TsumegoPosition.WHITE] / count[TsumegoPosition.WHITE];
    return black >= white ? TsumegoPosition.BLACK : TsumegoPosition.WHITE;
  }

  /** The empty points where a move of the problem may be played. */
  public static int emptyPoints(TsumegoPosition position) {
    int empty = 0;
    for (int y = 0; y < position.height(); y++) {
      for (int x = 0; x < position.width(); x++) {
        if (position.inRegion(x, y) && position.stoneAt(x, y) == TsumegoPosition.EMPTY) {
          empty++;
        }
      }
    }
    return empty;
  }

  /**
   * Builds the problem from a board in column-major order ({@code stones[x * height + y]}, the
   * layout of Lizzie's board), with the given attacker or {@link TsumegoPosition#EMPTY} to detect
   * it. Returns null when the board does not hold stones of both colours.
   */
  public static TsumegoPosition fromColumns(int width, int height, byte[] columns, byte attacker) {
    byte[] rows = new byte[width * height];
    for (int x = 0; x < width; x++) {
      for (int y = 0; y < height; y++) {
        rows[y * width + x] = columns[x * height + y];
      }
    }
    byte detected = detectAttacker(width, height, rows);
    if (detected == TsumegoPosition.EMPTY) {
      return null;
    }
    byte chosen = attacker == TsumegoPosition.EMPTY ? detected : attacker;
    return TsumegoPosition.fromBoard(width, height, rows, chosen, MARGIN);
  }
}
