package featurecat.lizzie.tsumego;

import java.util.Arrays;

/**
 * Fills the board around a life-and-death region so that a Go engine reads only the region: a solid
 * attacker wall two lines thick around it, the rest split into an attacker and a defender area of
 * about the same size, each full of eyes, and komi set so that the region decides the game.
 */
public final class TsumegoFrame {
  /** The filled board (EMPTY, BLACK or WHITE per point, row by row) and the komi for White. */
  public static final class Framed {
    public final byte[] stones;
    public final double komi;

    Framed(byte[] stones, double komi) {
      this.stones = stones;
      this.komi = komi;
    }
  }

  /** A point outside the region in {@link #build}'s board. */
  public static final byte OUTSIDE = SearchBoard.WALL;

  private static final double MAX_KOMI = 150;

  private TsumegoFrame() {}

  /**
   * @param board row by row: stones and empty points inside the region, {@link #OUTSIDE} everywhere
   *     else
   */
  public static Framed build(byte[] board, int width, int height, byte attacker) {
    byte defender = (byte) (3 - attacker);
    int minX = width, minY = height, maxX = -1, maxY = -1;
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        if (board[y * width + x] != OUTSIDE) {
          minX = Math.min(minX, x);
          maxX = Math.max(maxX, x);
          minY = Math.min(minY, y);
          maxY = Math.max(maxY, y);
        }
      }
    }
    byte[] out = new byte[width * height];
    if (maxX < 0) {
      return new Framed(out, 0);
    }
    // Work as if the region sat in the top-left corner: flip the axes where it lies further right
    // or down.
    boolean flipX = minX + maxX > width - 1;
    boolean flipY = minY + maxY > height - 1;
    int wallX = (flipX ? width - 1 - minX : maxX) + 2;
    int wallY = (flipY ? height - 1 - minY : maxY) + 2;
    int outside = 0;
    int wall = 0;
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        if (board[index(x, y, width, height, flipX, flipY)] == OUTSIDE) {
          outside++;
          if (x <= wallX && y <= wallY) {
            wall++;
          }
        }
      }
    }
    // The attacker's area grows from the corner along diagonals until it holds half of what lies
    // outside the region; the far corner is the defender's.
    int threshold = 0;
    int attackerArea = wall;
    while (attackerArea < outside / 2 && threshold <= width + height) {
      for (int y = 0; y < height; y++) {
        int x = threshold - y;
        if (x < 0 || x >= width || (x <= wallX && y <= wallY)) {
          continue;
        }
        if (board[index(x, y, width, height, flipX, flipY)] == OUTSIDE) {
          attackerArea++;
        }
      }
      threshold++;
    }
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        int i = index(x, y, width, height, flipX, flipY);
        byte c = board[i];
        if (c != OUTSIDE) {
          out[i] = c;
        } else {
          out[i] = (x <= wallX && y <= wallY) || x + y < threshold ? attacker : defender;
        }
      }
    }
    // Eyes on a lattice no two of which touch, away from the region and from the other colour.
    int blackArea = 0;
    int whiteArea = 0;
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        int i = index(x, y, width, height, flipX, flipY);
        if (board[i] != OUTSIDE) {
          continue;
        }
        byte c = out[i];
        if ((x + 2 * y) % 5 == 0 && surroundedBy(board, out, x, y, width, height, flipX, flipY)) {
          out[i] = TsumegoPosition.EMPTY;
        }
        if (c == TsumegoPosition.BLACK) {
          blackArea++;
        } else {
          whiteArea++;
        }
      }
    }
    // The frame's two areas balance. The region goes to the attacker except what a living defender
    // keeps, so the defender gets the region minus that: alive it wins by about what it keeps, dead
    // it loses by as much, and KataGo's win rate follows the life-and-death result (without this a
    // living defender still lost by the region's size and every move scored 0%).
    int region = 0;
    for (byte c : board) {
      if (c != OUTSIDE) {
        region++;
      }
    }
    int kept =
        Math.min(region / 2, (int) Math.round(KEPT_SHARE * room(board, width, height, attacker)));
    double bonus = region - kept;
    double komi = blackArea - whiteArea + (defender == TsumegoPosition.WHITE ? bonus : -bonus);
    return new Framed(out, Math.max(-MAX_KOMI, Math.min(MAX_KOMI, komi)));
  }

  /** Share of its room a living defender keeps, for the komi. */
  static final double KEPT_SHARE = 0.6;

  /**
   * The defender's stones and the points they reach inside the region without crossing attacker
   * stones or closed gaps (an empty point next to two attacker stones or frame points, or next to
   * one on the board's edge).
   */
  static int room(byte[] board, int width, int height, byte attacker) {
    byte defender = (byte) (3 - attacker);
    boolean[] seen = new boolean[board.length];
    int[] stack = new int[board.length];
    int top = 0;
    for (int p = 0; p < board.length; p++) {
      if (board[p] == defender) {
        seen[p] = true;
        stack[top++] = p;
      }
    }
    int count = top;
    while (top > 0) {
      int q = stack[--top];
      for (int n : neighbours(q, width, height)) {
        if (!seen[n]
            && board[n] != OUTSIDE
            && board[n] != attacker
            && !closed(board, n, width, height, attacker)) {
          seen[n] = true;
          stack[top++] = n;
          count++;
        }
      }
    }
    return count;
  }

  private static boolean closed(byte[] board, int p, int width, int height, byte attacker) {
    if (board[p] != TsumegoPosition.EMPTY) {
      return false;
    }
    int[] around = neighbours(p, width, height);
    int walls = 0;
    for (int n : around) {
      if (board[n] == attacker || board[n] == OUTSIDE) {
        walls++;
      }
    }
    return walls >= 2 || (around.length < 4 && walls >= 1);
  }

  private static int[] neighbours(int p, int width, int height) {
    int x = p % width;
    int y = p / width;
    int[] out = new int[4];
    int n = 0;
    if (x > 0) {
      out[n++] = p - 1;
    }
    if (x < width - 1) {
      out[n++] = p + 1;
    }
    if (y > 0) {
      out[n++] = p - width;
    }
    if (y < height - 1) {
      out[n++] = p + width;
    }
    return Arrays.copyOf(out, n);
  }

  private static boolean surroundedBy(
      byte[] board, byte[] out, int x, int y, int width, int height, boolean flipX, boolean flipY) {
    byte c = out[index(x, y, width, height, flipX, flipY)];
    int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    for (int[] d : steps) {
      int nx = x + d[0];
      int ny = y + d[1];
      if (nx < 0 || ny < 0 || nx >= width || ny >= height) {
        continue;
      }
      int j = index(nx, ny, width, height, flipX, flipY);
      if (board[j] != OUTSIDE || out[j] != c) {
        return false;
      }
    }
    return true;
  }

  private static int index(int x, int y, int width, int height, boolean flipX, boolean flipY) {
    int rx = flipX ? width - 1 - x : x;
    int ry = flipY ? height - 1 - y : y;
    return ry * width + rx;
  }
}
