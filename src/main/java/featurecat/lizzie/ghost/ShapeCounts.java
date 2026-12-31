package featurecat.lizzie.ghost;

import featurecat.lizzie.explorer.GoPosition;

/**
 * How often each 3x3 shape could be made in some games and how often it was, by a player and by the
 * people they played. A game has some 80,000 empty points over all its moves, so the shapes around
 * them are kept up to date stone by stone instead of being looked at anew.
 */
final class ShapeCounts {
  private static final int MINE = 0;
  private static final int MINE_OPEN = 1;
  private static final int OTHERS = 2;
  private static final int OTHERS_OPEN = 3;

  private final int[] counts = new int[Seen.SHAPES * 4];

  /** One game being read: the shape around every point, as Black and as White see it. */
  final class Reader {
    private final byte[] cells = new byte[Seen.POINTS];
    private final int[] around = Seen.emptyAround();

    /** Counts a move of {@code colour} on {@code board}, which it is about to be played on. */
    void count(GoPosition board, int move, byte colour, boolean own) {
      update(board);
      int open = own ? MINE_OPEN : OTHERS_OPEN;
      boolean black = colour == GoPosition.BLACK;
      for (int point = 0; point < cells.length; point++) {
        if (cells[point] == GoPosition.EMPTY) counts[4 * shape(point, black) + open]++;
      }
      if (cells[move] == GoPosition.EMPTY) counts[4 * shape(move, black) + (own ? MINE : OTHERS)]++;
    }

    private int shape(int point, boolean black) {
      return Seen.shape(black ? around[point] : Seen.swapped(around[point]), point);
    }

    private void update(GoPosition board) {
      for (int point = 0; point < cells.length; point++) {
        byte stone = board.get(point);
        if (stone == cells[point]) continue;
        cells[point] = stone;
        Seen.put(around, point, stone);
      }
    }
  }

  /**
   * How many times as often the player makes the shape as their opponents did, at most {@code most}
   * either way.
   *
   * @param doubt how many times a shape must be expected before the player's own count is believed
   */
  double liking(int shape, double doubt, double most) {
    int at = 4 * shape;
    int mine = counts[at + MINE];
    int mineOpen = counts[at + MINE_OPEN];
    int open = mineOpen + counts[at + OTHERS_OPEN];
    if (open == 0) return 1;
    double usual = (mine + counts[at + OTHERS]) / (double) open;
    double liking = (mine + doubt) / (mineOpen * usual + doubt);
    return Math.max(1 / most, Math.min(most, liking));
  }
}
