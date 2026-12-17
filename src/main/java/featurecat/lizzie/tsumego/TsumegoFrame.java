package featurecat.lizzie.tsumego;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Fills the board around a life-and-death region so that a Go engine reads only the region: a solid
 * attacker wall two lines thick around it, the rest split into an attacker and a defender area full
 * of eyes, sized so that the region decides the game at a komi near zero.
 */
public final class TsumegoFrame {
  /** The filled board (EMPTY, BLACK or WHITE per point, row by row) and the komi for White. */
  public static final class Framed {
    public final byte[] stones;
    public final double komi;

    /**
     * The stones of each ko-threat block ({@link #build(byte[], int, int, byte, byte)}), one array
     * of points per block; empty without threats.
     */
    public final int[][] threatBlocks;

    Framed(byte[] stones, double komi) {
      this(stones, komi, new int[0][]);
    }

    Framed(byte[] stones, double komi, int[][] threatBlocks) {
      this.stones = stones;
      this.komi = komi;
      this.threatBlocks = threatBlocks;
    }
  }

  /** Ko threats given to one side at most. */
  static final int THREATS = 3;

  /** Rows and columns of a threat block: a straight four inside a ring of stones. */
  static final int BLOCK_ROWS = 3;

  static final int BLOCK_COLUMNS = 6;

  /** A point outside the region in {@link #build}'s board. */
  public static final byte OUTSIDE = SearchBoard.WALL;

  private static final double MAX_KOMI = 150;

  private TsumegoFrame() {}

  /**
   * @param board row by row: stones and empty points inside the region, {@link #OUTSIDE} everywhere
   *     else
   */
  public static Framed build(byte[] board, int width, int height, byte attacker) {
    return build(board, width, height, attacker, (byte) 0);
  }

  /**
   * As {@link #build(byte[], int, int, byte)}, with up to {@link #THREATS} ko threats for {@code
   * threatsFor} (0 for none). Each threat is a block of the other colour inside {@code
   * threatsFor}'s area that lives by a straight four alone: a stone inside the four threatens to
   * kill it, and the other side must answer. A result that needs a ko then fails for the side
   * without threats, whether the ko is direct or approached (缓气劫), while a clean result holds:
   * {@link TsumegoJudge} counts a result as reached only if every block also lives, so winning a ko
   * by giving up a block does not count either.
   */
  public static Framed build(byte[] board, int width, int height, byte attacker, byte threatsFor) {
    return build(board, width, height, attacker, threatsFor, THREATS);
  }

  /** As {@link #build(byte[], int, int, byte, byte)} with at most {@code threats} blocks. */
  public static Framed build(
      byte[] board, int width, int height, byte attacker, byte threatsFor, int threats) {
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
    // The region goes to the attacker except what a living defender keeps, so the defender gets
    // the region minus that elsewhere: alive it wins by about what it keeps, dead it loses by as
    // much, and KataGo's win rate follows the life-and-death result (without this a living
    // defender still lost by the region's size and every move scored 0%).
    int region = 0;
    for (byte c : board) {
      if (c != OUTSIDE) {
        region++;
      }
    }
    int kept =
        Math.min(region / 2, (int) Math.round(KEPT_SHARE * room(board, width, height, attacker)));
    int bonus = region - kept;
    // That share comes as frame area, not komi: the attacker's area grows from the corner along
    // diagonals, point by point, until the defender's is larger by it, so the komi stays near
    // zero. KataGo judges best near an ordinary komi, and past its komi limit the region no longer
    // decides the game. Threat blocks change colour inside the other area, so the split makes room
    // for as many as it plans, and plans one fewer while they do not all fit.
    boolean[] inBlock = new boolean[width * height];
    int[][] blocks = new int[0][];
    for (int planned = threatsFor == 0 ? 0 : threats; planned >= 0; planned--) {
      int cells = (threatsFor == defender ? -1 : 1) * planned * BLOCK_ROWS * BLOCK_COLUMNS;
      int target = (outside - bonus) / 2 + cells;
      int threshold = 0;
      int partial = 0;
      int attackerArea = wall;
      grow:
      while (threshold <= width + height) {
        for (int y = 0; y < height; y++) {
          int x = threshold - y;
          if (x < 0 || x >= width || (x <= wallX && y <= wallY)) {
            continue;
          }
          if (attackerArea >= target) {
            partial = y;
            break grow;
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
            boolean attackers =
                (x <= wallX && y <= wallY)
                    || x + y < threshold
                    || (x + y == threshold && y < partial);
            out[i] = attackers ? attacker : defender;
          }
        }
      }
      Arrays.fill(inBlock, false);
      blocks =
          planned == 0
              ? new int[0][]
              : placeThreats(
                  board,
                  out,
                  inBlock,
                  width,
                  height,
                  flipX,
                  flipY,
                  threatsFor,
                  wallX,
                  wallY,
                  planned);
      if (blocks.length == planned) {
        break;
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
        if (inBlock[i]) {
          // A block and the four inside it count for the block's colour while it lives.
          if (threatsFor == TsumegoPosition.WHITE) {
            blackArea++;
          } else {
            whiteArea++;
          }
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
    double komi = blackArea - whiteArea + (defender == TsumegoPosition.WHITE ? bonus : -bonus);
    return new Framed(out, Math.max(-MAX_KOMI, Math.min(MAX_KOMI, komi)), blocks);
  }

  /**
   * Puts up to {@code count} threat blocks of the colour other than {@code threatsFor} into {@code
   * threatsFor}'s area, as far from the region as they fit, each with a ring of {@code
   * threatsFor}'s stones (or the board's edge) around it and away from the wall. Returns each
   * block's stones.
   */
  private static int[][] placeThreats(
      byte[] board,
      byte[] out,
      boolean[] inBlock,
      int width,
      int height,
      boolean flipX,
      boolean flipY,
      byte threatsFor,
      int wallX,
      int wallY,
      int count) {
    byte colour = (byte) (3 - threatsFor);
    boolean[] used = new boolean[width * height];
    List<int[]> blocks = new ArrayList<>();
    // Farthest from the region first: it sits at the (flipped) top-left.
    for (int sum = width + height; sum >= 0 && blocks.size() < count; sum--) {
      for (int y0 = 0; y0 < height && blocks.size() < count; y0++) {
        for (int rotate = 0; rotate < 2 && blocks.size() < count; rotate++) {
          int rows = rotate == 0 ? BLOCK_ROWS : BLOCK_COLUMNS;
          int cols = rotate == 0 ? BLOCK_COLUMNS : BLOCK_ROWS;
          int x0 = sum - y0 - (cols - 1) - (rows - 1);
          if (x0 < 0 || x0 + cols > width || y0 + rows > height) {
            continue;
          }
          if (!fits(board, out, used, x0, y0, rows, cols, width, height, flipX, flipY, threatsFor)
              || x0 <= wallX + 1 && y0 <= wallY + 1) {
            continue;
          }
          int[] stones = new int[rows * cols - 4];
          int n = 0;
          for (int y = y0 - 1; y <= y0 + rows; y++) {
            for (int x = x0 - 1; x <= x0 + cols; x++) {
              if (x >= 0 && y >= 0 && x < width && y < height) {
                used[index(x, y, width, height, flipX, flipY)] = true;
              }
            }
          }
          for (int y = y0; y < y0 + rows; y++) {
            for (int x = x0; x < x0 + cols; x++) {
              int i = index(x, y, width, height, flipX, flipY);
              inBlock[i] = true;
              // The straight four runs along the block's middle line, between its end stones.
              int along = rotate == 0 ? x - x0 : y - y0;
              int across = rotate == 0 ? y - y0 : x - x0;
              boolean inside = across == 1 && along >= 1 && along <= 4;
              if (inside) {
                out[i] = TsumegoPosition.EMPTY;
              } else {
                out[i] = colour;
                stones[n++] = i;
              }
            }
          }
          blocks.add(stones);
        }
      }
    }
    return blocks.toArray(new int[0][]);
  }

  /** Whether a block and the ring around it lie in {@code owner}'s area, clear of other blocks. */
  private static boolean fits(
      byte[] board,
      byte[] out,
      boolean[] used,
      int x0,
      int y0,
      int rows,
      int cols,
      int width,
      int height,
      boolean flipX,
      boolean flipY,
      byte owner) {
    for (int y = y0 - 1; y <= y0 + rows; y++) {
      for (int x = x0 - 1; x <= x0 + cols; x++) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
          continue;
        }
        int i = index(x, y, width, height, flipX, flipY);
        if (board[i] != OUTSIDE || out[i] != owner || used[i]) {
          return false;
        }
      }
    }
    return true;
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
