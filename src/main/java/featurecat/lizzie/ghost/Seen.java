package featurecat.lizzie.ghost;

import featurecat.lizzie.explorer.GoPosition;

/**
 * What a player sees on a 19x19 board, so that things that look alike can be counted together: own
 * stones are {@link GoPosition#BLACK} and the other side's {@link GoPosition#WHITE}, whichever
 * colour the player has, and turned or mirrored is the same.
 */
final class Seen {
  private static final int SIZE = 19;
  static final int POINTS = SIZE * SIZE;

  /** A corner reaches to the line before the middle one. */
  private static final int CORNER = 9;

  private static final byte EDGE = 3;
  private static final int[][] AROUND = {
    {-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}
  };
  private static final long[] TABLE = new long[2 * POINTS];
  private static final short[] LOOKS = new short[1 << 16];
  private static final byte[] EDGES = new byte[POINTS];

  /** How many different numbers {@link #shape} gives. */
  static final int SHAPES;

  static {
    int[] numbers = new int[LOOKS.length];
    int looks = 0;
    for (int around = 0; around < LOOKS.length; around++) {
      LOOKS[around] = (short) look(around, numbers, looks);
      looks = Math.max(looks, LOOKS[around] + 1);
    }
    SHAPES = looks * 16;
    for (int point = 0; point < POINTS; point++) {
      int column = Math.min(point % SIZE, SIZE - 1 - point % SIZE);
      int row = Math.min(point / SIZE, SIZE - 1 - point / SIZE);
      EDGES[point] =
          (byte) (Math.min(3, Math.min(column, row)) * 4 + Math.min(3, Math.max(column, row)));
    }
    java.util.SplittableRandom random = new java.util.SplittableRandom(0x67686F7374L);
    for (int i = 0; i < TABLE.length; i++) TABLE[i] = random.nextLong();
  }

  private Seen() {}

  /** The board with the stones of {@code own} as black ones. */
  static byte[] from(GoPosition board, byte own) {
    byte[] cells = board.copyCells();
    if (own == GoPosition.BLACK) return cells;
    for (int i = 0; i < cells.length; i++) {
      if (cells[i] != GoPosition.EMPTY) {
        cells[i] = cells[i] == own ? GoPosition.BLACK : GoPosition.WHITE;
      }
    }
    return cells;
  }

  /** The number of the eight points around {@code point} and how near the edge it is. */
  static int shape(byte[] cells, int point) {
    int x = point % SIZE;
    int y = point / SIZE;
    int around = 0;
    for (int i = 0; i < 8; i++) {
      int nx = x + AROUND[i][0];
      int ny = y + AROUND[i][1];
      boolean off = nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE;
      around |= (off ? EDGE : cells[ny * SIZE + nx]) << 2 * i;
    }
    return shape(around, point);
  }

  /**
   * The same from what is around {@code point}: two bits for each neighbour in the order of {@link
   * #AROUND}. Turned and mirrored ways to look are one, up to the fourth line from the edge.
   */
  static int shape(int around, int point) {
    return LOOKS[around] * 16 + EDGES[point];
  }

  /** What is around every point of an empty board. */
  static int[] emptyAround() {
    int[] around = new int[POINTS];
    for (int point = 0; point < POINTS; point++) {
      for (int i = 0; i < 8; i++) {
        int x = point % SIZE + AROUND[i][0];
        int y = point / SIZE + AROUND[i][1];
        if (x < 0 || y < 0 || x >= SIZE || y >= SIZE) around[point] |= EDGE << 2 * i;
      }
    }
    return around;
  }

  /** Puts {@code stone}, or nothing, on {@code point} for all its neighbours. */
  static void put(int[] around, int point, byte stone) {
    for (int i = 0; i < 8; i++) {
      int x = point % SIZE - AROUND[i][0];
      int y = point / SIZE - AROUND[i][1];
      if (x < 0 || y < 0 || x >= SIZE || y >= SIZE) continue;
      int neighbour = y * SIZE + x;
      around[neighbour] = around[neighbour] & ~(3 << 2 * i) | stone << 2 * i;
    }
  }

  /** The same with the colours of the stones exchanged. */
  static int swapped(int around) {
    return (around & 0x5555) << 1 | (around & 0xAAAA) >> 1;
  }

  /** Numbers the ways eight points can look that are different when turned and mirrored. */
  private static int look(int around, int[] numbers, int next) {
    int smallest = Integer.MAX_VALUE;
    for (int turn = 0; turn < 8; turn += 2) {
      int one = 0;
      int mirrored = 0;
      for (int i = 0; i < 8; i++) {
        one = one * 4 + (around >> 2 * ((turn + i) % 8) & 3);
        mirrored = mirrored * 4 + (around >> 2 * ((turn + 8 - i) % 8) & 3);
      }
      smallest = Math.min(smallest, Math.min(one, mirrored));
    }
    if (numbers[smallest] == 0) numbers[smallest] = next + 1;
    return numbers[smallest] - 1;
  }

  /** Which corner a point is in, 0 to 3; -1 on the two middle lines. */
  static int cornerOf(int point) {
    int x = point % SIZE;
    int y = point / SIZE;
    if (x == CORNER || y == CORNER) return -1;
    return (x > CORNER ? 1 : 0) + (y > CORNER ? 2 : 0);
  }

  /** The corner that {@code point} is in as it stands now; null on the middle lines. */
  static Corner corner(byte[] cells, int point) {
    int where = cornerOf(point);
    if (where < 0) return null;
    long straight = 0;
    long mirrored = 0;
    for (int row = 0; row < CORNER; row++) {
      for (int column = 0; column < CORNER; column++) {
        byte stone = cells[at(where, column, row)];
        if (stone == GoPosition.EMPTY) continue;
        int offset = stone == GoPosition.BLACK ? 0 : SIZE * SIZE;
        straight ^= TABLE[offset + row * SIZE + column];
        mirrored ^= TABLE[offset + column * SIZE + row];
      }
    }
    return new Corner(
        where, Math.min(straight, mirrored), straight <= mirrored, straight >= mirrored);
  }

  private static int at(int where, int column, int row) {
    int x = (where & 1) == 0 ? column : SIZE - 1 - column;
    int y = (where & 2) == 0 ? row : SIZE - 1 - row;
    return y * SIZE + x;
  }

  /**
   * One corner, laid over the top left one.
   *
   * @param straight whether the key is the corner's own
   * @param mirrored whether it is the one of its mirror image; both when it is its own
   */
  record Corner(int where, long key, boolean straight, boolean mirrored) {
    /** A point of the board as it lies in the corner that all alike ones are turned into. */
    int canonical(int point) {
      int x = point % SIZE;
      int y = point / SIZE;
      int column = (where & 1) == 0 ? x : SIZE - 1 - x;
      int row = (where & 2) == 0 ? y : SIZE - 1 - y;
      int own = row * SIZE + column;
      int other = column * SIZE + row;
      return straight && mirrored ? Math.min(own, other) : straight ? own : other;
    }
  }
}
