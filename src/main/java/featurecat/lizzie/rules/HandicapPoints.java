package featurecat.lizzie.rules;

/**
 * The points of a fixed handicap on any board, by the rules of the Go Text Protocol: the corner
 * points sit on the third line of boards under 13 lines and on the fourth line otherwise; side and
 * centre points need an odd board of at least nine lines.
 */
public final class HandicapPoints {
  private static final int SMALLEST = 7;
  private static final int SMALLEST_WITH_SIDES = 9;
  private static final int FOURTH_LINE_FROM = 13;

  private HandicapPoints() {}

  /** The most stones the board takes, or 0. */
  public static int most(int width, int height) {
    if (of(width, height, 9).length > 0) return 9;
    return of(width, height, 4).length;
  }

  /** The points as {@code {x, y}}, or none when the board does not take that many stones. */
  public static int[][] of(int width, int height, int handicap) {
    if (handicap < 2 || handicap > 9 || width < SMALLEST || height < SMALLEST) return new int[0][];
    boolean sides =
        width % 2 == 1
            && height % 2 == 1
            && width >= SMALLEST_WITH_SIDES
            && height >= SMALLEST_WITH_SIDES;
    if (handicap > 4 && !sides) return new int[0][];
    int left = width < FOURTH_LINE_FROM ? 2 : 3;
    int top = height < FOURTH_LINE_FROM ? 2 : 3;
    int right = width - 1 - left;
    int bottom = height - 1 - top;
    int middle = width / 2;
    int centre = height / 2;
    switch (handicap) {
      case 2:
        return new int[][] {{left, bottom}, {right, top}};
      case 3:
        return new int[][] {{left, top}, {right, top}, {left, bottom}};
      default:
        break;
    }
    int[][] points = new int[handicap][];
    int n = 0;
    for (int[] corner : new int[][] {{left, top}, {left, bottom}, {right, top}, {right, bottom}}) {
      points[n++] = corner;
    }
    if (handicap >= 8) {
      points[n++] = new int[] {middle, top};
      points[n++] = new int[] {middle, bottom};
    }
    if (handicap >= 6) {
      points[n++] = new int[] {left, centre};
      points[n++] = new int[] {right, centre};
    }
    if (handicap % 2 == 1) points[n] = new int[] {middle, centre};
    return points;
  }
}
