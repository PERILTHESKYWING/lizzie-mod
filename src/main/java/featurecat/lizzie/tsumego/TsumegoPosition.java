package featurecat.lizzie.tsumego;

import java.util.Arrays;

/**
 * A life-and-death problem: the stones, the region where moves may be played, and which colour
 * attacks. Everything outside the region counts as the attacker's living wall. Immutable.
 *
 * <p>Colours are {@link #EMPTY}, {@link #BLACK} and {@link #WHITE}; coordinates are (x, y) with (0,
 * 0) at the top left.
 */
public final class TsumegoPosition {
  public static final byte EMPTY = SearchBoard.EMPTY;
  public static final byte BLACK = SearchBoard.BLACK;
  public static final byte WHITE = SearchBoard.WHITE;

  private final int width;
  private final int height;
  private final byte[] stones;
  private final boolean[] region;
  private final boolean[] safe;
  private final boolean[] target;
  private final byte attacker;

  private TsumegoPosition(
      int width,
      int height,
      byte[] stones,
      boolean[] region,
      boolean[] safe,
      boolean[] target,
      byte attacker) {
    this.width = width;
    this.height = height;
    this.stones = stones;
    this.region = region;
    this.safe = safe;
    this.target = target;
    this.attacker = attacker;
  }

  /**
   * Builds a problem from a whole board. The region is the bounding box of all stones, grown by
   * {@code margin} lines on each side where a defender stone reaches the box edge (never past the
   * board edge); every defender stone is a target, and attacker stones on the outer edge of the
   * stones' bounding box are safe (they stand for the attacker's outside strength).
   *
   * @param stones {@code width * height} colours, row by row
   */
  public static TsumegoPosition fromBoard(
      int width, int height, byte[] stones, byte attacker, int margin) {
    int minX = width, minY = height, maxX = -1, maxY = -1;
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        if (stones[y * width + x] != EMPTY) {
          minX = Math.min(minX, x);
          maxX = Math.max(maxX, x);
          minY = Math.min(minY, y);
          maxY = Math.max(maxY, y);
        }
      }
    }
    boolean[] region = new boolean[width * height];
    boolean[] safe = new boolean[width * height];
    boolean[] target = new boolean[width * height];
    if (maxX < 0) {
      return new TsumegoPosition(width, height, stones.clone(), region, safe, target, attacker);
    }
    // Grow the box only on sides where a defender stone reaches the box edge: there the defender
    // could otherwise touch the wall. Sides closed by attacker stones stay tight.
    byte defender = (byte) (3 - attacker);
    boolean left = false, right = false, top = false, bottom = false;
    for (int y = minY; y <= maxY; y++) {
      left |= stones[y * width + minX] == defender;
      right |= stones[y * width + maxX] == defender;
    }
    for (int x = minX; x <= maxX; x++) {
      top |= stones[minY * width + x] == defender;
      bottom |= stones[maxY * width + x] == defender;
    }
    int rx0 = Math.max(0, minX - (left ? margin : 0));
    int rx1 = Math.min(width - 1, maxX + (right ? margin : 0));
    int ry0 = Math.max(0, minY - (top ? margin : 0));
    int ry1 = Math.min(height - 1, maxY + (bottom ? margin : 0));
    for (int y = ry0; y <= ry1; y++) {
      for (int x = rx0; x <= rx1; x++) {
        int i = y * width + x;
        region[i] = true;
        byte s = stones[i];
        if (s == defender) {
          target[i] = true;
        } else if (s == attacker) {
          boolean outerEdge =
              (x == minX && minX > 0)
                  || (x == maxX && maxX < width - 1)
                  || (y == minY && minY > 0)
                  || (y == maxY && maxY < height - 1);
          safe[i] = outerEdge;
        }
      }
    }
    return new TsumegoPosition(width, height, stones.clone(), region, safe, target, attacker);
  }

  /**
   * Builds a problem whose region is the defender's enclosure: the points its stones reach over
   * empty points and its own stones, the attacker stones touching those points, and the empty
   * points next to those attacker stones (so a wall stone can still be captured by filling its
   * outside liberty). Everything further out is the attacker's wall, so the defender cannot wander
   * off into the open board. Every defender stone is a target.
   *
   * @param stones {@code width * height} colours, row by row
   */
  public static TsumegoPosition enclosed(int width, int height, byte[] stones, byte attacker) {
    byte defender = (byte) (3 - attacker);
    int n = width * height;
    boolean[] room = new boolean[n];
    int[] stack = new int[n];
    int top = 0;
    for (int i = 0; i < n; i++) {
      if (stones[i] == defender) {
        room[i] = true;
        stack[top++] = i;
      }
    }
    while (top > 0) {
      int p = stack[--top];
      for (int q : neighbours(p, width, height)) {
        if (q >= 0 && !room[q] && stones[q] != attacker) {
          room[q] = true;
          stack[top++] = q;
        }
      }
    }
    boolean[] region = room.clone();
    for (int i = 0; i < n; i++) {
      if (stones[i] != attacker || !touches(room, i, width, height)) {
        continue;
      }
      region[i] = true;
      for (int q : neighbours(i, width, height)) {
        if (q >= 0 && stones[q] == EMPTY) {
          region[q] = true;
        }
      }
    }
    boolean[] target = new boolean[n];
    for (int i = 0; i < n; i++) {
      target[i] = region[i] && stones[i] == defender;
    }
    return new TsumegoPosition(
        width, height, stones.clone(), region, new boolean[n], target, attacker);
  }

  private static int[] neighbours(int p, int width, int height) {
    int x = p % width;
    int y = p / width;
    return new int[] {
      x > 0 ? p - 1 : -1,
      x < width - 1 ? p + 1 : -1,
      y > 0 ? p - width : -1,
      y < height - 1 ? p + width : -1
    };
  }

  private static boolean touches(boolean[] set, int p, int width, int height) {
    for (int q : neighbours(p, width, height)) {
      if (q >= 0 && set[q]) {
        return true;
      }
    }
    return false;
  }

  /**
   * Parses a diagram, one string per row: {@code X} black, {@code O} white, {@code .} empty, {@code
   * #} outside the region (the attacker's wall). Black and white stones written as {@code x}/{@code
   * o} are attacker stones marked safe. All defender stones are targets.
   */
  public static TsumegoPosition parse(byte attacker, String... rows) {
    int height = rows.length;
    int width = rows[0].length();
    byte[] stones = new byte[width * height];
    boolean[] region = new boolean[width * height];
    boolean[] safe = new boolean[width * height];
    boolean[] target = new boolean[width * height];
    byte defender = (byte) (3 - attacker);
    for (int y = 0; y < height; y++) {
      if (rows[y].length() != width) {
        throw new IllegalArgumentException("row " + y + " has a different width");
      }
      for (int x = 0; x < width; x++) {
        int i = y * width + x;
        char c = rows[y].charAt(x);
        region[i] = c != '#';
        switch (c) {
          case 'X':
          case 'x':
            stones[i] = BLACK;
            break;
          case 'O':
          case 'o':
            stones[i] = WHITE;
            break;
          case '.':
          case '#':
            break;
          default:
            throw new IllegalArgumentException("unknown diagram character " + c);
        }
        safe[i] = (c == 'x' || c == 'o') && stones[i] == attacker;
        target[i] = stones[i] == defender;
      }
    }
    return new TsumegoPosition(width, height, stones, region, safe, target, attacker);
  }

  /** Returns a copy with {@code stone} placed at (x, y) (or removed when EMPTY). */
  public TsumegoPosition with(int x, int y, byte stone) {
    byte[] s = stones.clone();
    boolean[] t = target.clone();
    int i = y * width + x;
    s[i] = stone;
    t[i] = stone == defender();
    return new TsumegoPosition(width, height, s, region, safe, t, attacker);
  }

  /**
   * The position after {@code colour} plays at (x, y), captures included; null when the move is
   * illegal there (occupied, outside the region, or suicide). The region and safe stones stay as
   * they are; a new defender stone is a target like the others.
   */
  public TsumegoPosition play(int x, int y, byte colour) {
    if (!inRegion(x, y) || stoneAt(x, y) != EMPTY) {
      return null;
    }
    SearchBoard board = new SearchBoard(this);
    if (!board.play(board.pointAt(x, y), colour, true)) {
      return null;
    }
    byte[] s = stones.clone();
    boolean[] t = target.clone();
    for (int yy = 0; yy < height; yy++) {
      for (int xx = 0; xx < width; xx++) {
        int i = yy * width + xx;
        if (region[i]) {
          s[i] = board.at(board.pointAt(xx, yy));
          t[i] = s[i] == defender() && (target[i] || (xx == x && yy == y));
        }
      }
    }
    return new TsumegoPosition(width, height, s, region, safe, t, attacker);
  }

  /** True when every target stone has been captured. */
  boolean targetsGone() {
    for (int i = 0; i < stones.length; i++) {
      if (target[i] && stones[i] == defender()) {
        return false;
      }
    }
    return true;
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  public byte attacker() {
    return attacker;
  }

  public byte defender() {
    return (byte) (3 - attacker);
  }

  public byte stoneAt(int x, int y) {
    return stones[y * width + x];
  }

  public boolean inRegion(int x, int y) {
    return region[y * width + x];
  }

  public boolean isSafe(int x, int y) {
    return safe[y * width + x];
  }

  public boolean isTarget(int x, int y) {
    return target[y * width + x];
  }

  /** Number of empty points inside the region. */
  public int emptyPoints() {
    int n = 0;
    for (int i = 0; i < stones.length; i++) {
      if (region[i] && stones[i] == EMPTY) {
        n++;
      }
    }
    return n;
  }

  @Override
  public boolean equals(Object o) {
    if (!(o instanceof TsumegoPosition)) {
      return false;
    }
    TsumegoPosition p = (TsumegoPosition) o;
    return width == p.width
        && height == p.height
        && attacker == p.attacker
        && Arrays.equals(stones, p.stones)
        && Arrays.equals(region, p.region)
        && Arrays.equals(safe, p.safe)
        && Arrays.equals(target, p.target);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(stones) * 31 + Arrays.hashCode(region) + attacker;
  }
}
