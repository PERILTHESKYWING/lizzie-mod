package featurecat.lizzie.tsumego;

import java.util.Random;

/**
 * Random corner shapes to start a problem from, the way a person sketches one: a defender group
 * enclosing some room in the corner, the attacker's stones around it, then a few stones thrown in
 * or taken away so that the shape has a weakness worth a problem.
 */
final class CornerSeed {
  static final int SIZE = 19;

  /** The largest box a seed may use: a problem stays within a quarter of the board. */
  static final int MAX_BOX = 9;

  private CornerSeed() {}

  /**
   * A seed in the top-left corner of a 19x19 board, row by row, or null when the random shape broke
   * a rule (a stone without liberties, too small or too large).
   *
   * <p>Shapes follow what 5d+ problems look like rather than a solid ring: the room runs down both
   * sides of the corner, the defender's wall has gaps and diagonal links, and the attacker's stones
   * keep loose contact (one-space and diagonal steps) instead of a closed second line. The region
   * the solver uses is the stones' box with everything outside it the attacker's, so a gap in the
   * outermost line leads nowhere.
   */
  static byte[] next(Random random, byte attacker) {
    byte defender = (byte) (3 - attacker);
    int w = 3 + random.nextInt(6);
    int h = 2 + random.nextInt(5);
    double bend = 0.6 + 2 * random.nextDouble();
    int[] height = new int[w];
    int area = 0;
    for (int x = 0; x < w; x++) {
      double f = 1 - Math.pow((x + 0.5) / w, bend);
      int y = (int) Math.round(h * Math.pow(Math.max(0, f), 1 / bend));
      if (random.nextInt(4) == 0) {
        y += random.nextBoolean() ? 1 : -1;
      }
      height[x] = Math.max(1, Math.min(x == 0 ? h + 1 : height[x - 1], y));
      area += height[x];
    }
    if (area < 5 || area > 20) {
      return null;
    }
    byte[] stones = new byte[SIZE * SIZE];
    // The defender's stones close the room in, with a few left out (cutting points, open walls).
    for (int y = 0; y <= MAX_BOX; y++) {
      for (int x = 0; x <= MAX_BOX; x++) {
        int gaps = x == 0 || y == 0 ? DEFENDER_EDGE_GAPS : DEFENDER_GAPS;
        if (!inRoom(x, y, height)
            && nextToRoom(x, y, height, true)
            && random.nextInt(100) >= gaps) {
          stones[y * SIZE + x] = defender;
        }
      }
    }
    // The attacker's stones touch the defender from outside, loosely.
    for (int y = 0; y <= MAX_BOX; y++) {
      for (int x = 0; x <= MAX_BOX; x++) {
        int i = y * SIZE + x;
        if (stones[i] != TsumegoPosition.EMPTY
            || inRoom(x, y, height)
            || !touches(stones, x, y, defender, false)) {
          continue;
        }
        int keep = x == 0 || y == 0 ? EDGE_KEEP : ATTACKER_KEEP;
        if (random.nextInt(100) < keep) {
          stones[i] = attacker;
        }
      }
    }
    // A few loose attacker stones further out, as the surrounding position would leave them.
    for (int y = 0; y <= MAX_BOX; y++) {
      for (int x = 0; x <= MAX_BOX; x++) {
        int i = y * SIZE + x;
        if (stones[i] == TsumegoPosition.EMPTY
            && !inRoom(x, y, height)
            && !touches(stones, x, y, defender, true)
            && touches(stones, x, y, attacker, true)
            && random.nextInt(100) < OUTER_KEEP) {
          stones[i] = attacker;
        }
      }
    }
    int edits = 2 + random.nextInt(3);
    for (int i = 0; i < edits; i++) {
      perturb(random, stones, height, attacker, defender);
    }
    if (random.nextBoolean()) {
      stones = transpose(stones);
    }
    return acceptable(stones, defender) ? stones : null;
  }

  /** Percent of the defender's wall points left open. */
  static final int DEFENDER_GAPS = 18;

  /**
   * The same on the first line: real problems leave the ends of the wall open more often than not
   * (about one stone in eight is on the first line, against one in four in closed sketches).
   */
  static final int DEFENDER_EDGE_GAPS = 50;

  /** Percent of the points next to the defender's wall that get an attacker stone. */
  static final int ATTACKER_KEEP = 80;

  /** The same on the first line. */
  static final int EDGE_KEEP = 60;

  /** Percent of the points two steps out from the defender that get a loose attacker stone. */
  static final int OUTER_KEEP = 8;

  private static void perturb(
      Random random, byte[] stones, int[] height, byte attacker, byte defender) {
    int w = height.length;
    int kind = random.nextInt(10);
    if (kind < 3) {
      // Take a stone out of the defender's ring: a cutting point or a missing eye wall.
      int x = random.nextInt(w + 1);
      int y = random.nextInt(height[0] + 2);
      if (stones[y * SIZE + x] == defender) {
        stones[y * SIZE + x] = TsumegoPosition.EMPTY;
      }
    } else if (kind < 6) {
      // An attacker stone already inside the room.
      int x = random.nextInt(w);
      int y = random.nextInt(height[x]);
      stones[y * SIZE + x] = attacker;
    } else if (kind < 8) {
      // A defender stone inside the room.
      int x = random.nextInt(w);
      int y = random.nextInt(height[x]);
      stones[y * SIZE + x] = defender;
    } else {
      // An attacker stone pushed against the defender on the first line.
      int x = w + 1 < MAX_BOX ? w + 1 : w;
      if (random.nextBoolean()) {
        stones[x] = attacker;
        stones[x - 1] = stones[x - 1] == defender ? defender : attacker;
      } else {
        int y = height[0] + 1;
        stones[y * SIZE] = attacker;
      }
    }
  }

  private static boolean inRoom(int x, int y, int[] height) {
    return x < height.length && y < height[x];
  }

  private static boolean nextToRoom(int x, int y, int[] height, boolean diagonal) {
    for (int dy = -1; dy <= 1; dy++) {
      for (int dx = -1; dx <= 1; dx++) {
        if ((dx == 0) == (dy == 0) || diagonal) {
          if ((dx != 0 || dy != 0)
              && x + dx >= 0
              && y + dy >= 0
              && inRoom(x + dx, y + dy, height)) {
            return true;
          }
        }
      }
    }
    return false;
  }

  private static boolean touches(byte[] stones, int x, int y, byte colour, boolean diagonal) {
    for (int dy = -1; dy <= 1; dy++) {
      for (int dx = -1; dx <= 1; dx++) {
        if ((dx == 0 && dy == 0) || (!diagonal && dx != 0 && dy != 0)) {
          continue;
        }
        int nx = x + dx;
        int ny = y + dy;
        if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && stones[ny * SIZE + nx] == colour) {
          return true;
        }
      }
    }
    return false;
  }

  static byte[] transpose(byte[] stones) {
    byte[] out = new byte[stones.length];
    for (int y = 0; y < SIZE; y++) {
      for (int x = 0; x < SIZE; x++) {
        out[x * SIZE + y] = stones[y * SIZE + x];
      }
    }
    return out;
  }

  static byte[] mirror(byte[] stones) {
    byte[] out = new byte[stones.length];
    for (int y = 0; y < SIZE; y++) {
      for (int x = 0; x < SIZE; x++) {
        out[y * SIZE + SIZE - 1 - x] = stones[y * SIZE + x];
      }
    }
    return out;
  }

  /**
   * The rules a seed must keep: every block has a liberty, every stone has a neighbour within one
   * point (no stray stones), the defender has at least 5 stones, and the stones fit in a corner box
   * of at most {@link #MAX_BOX} + 1 lines.
   */
  static boolean acceptable(byte[] stones, byte defender) {
    int defenderStones = 0;
    int minX = SIZE, maxX = -1, maxY = -1;
    for (int y = 0; y < SIZE; y++) {
      for (int x = 0; x < SIZE; x++) {
        byte c = stones[y * SIZE + x];
        if (c == TsumegoPosition.EMPTY) {
          continue;
        }
        minX = Math.min(minX, x);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
        if (c == defender) {
          defenderStones++;
        }
        if (!touches(stones, x, y, TsumegoPosition.BLACK, true)
            && !touches(stones, x, y, TsumegoPosition.WHITE, true)) {
          return false;
        }
        if (!hasLiberty(stones, x, y)) {
          return false;
        }
      }
    }
    return defenderStones >= 5 && maxX - minX <= MAX_BOX && maxY <= MAX_BOX;
  }

  private static boolean hasLiberty(byte[] stones, int x0, int y0) {
    byte colour = stones[y0 * SIZE + x0];
    boolean[] seen = new boolean[stones.length];
    int[] stack = new int[stones.length];
    int top = 0;
    stack[top++] = y0 * SIZE + x0;
    seen[y0 * SIZE + x0] = true;
    while (top > 0) {
      int p = stack[--top];
      int x = p % SIZE;
      int y = p / SIZE;
      int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      for (int[] dd : d) {
        int nx = x + dd[0];
        int ny = y + dd[1];
        if (nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE) {
          continue;
        }
        int q = ny * SIZE + nx;
        if (stones[q] == TsumegoPosition.EMPTY) {
          return true;
        }
        if (stones[q] == colour && !seen[q]) {
          seen[q] = true;
          stack[top++] = q;
        }
      }
    }
    return false;
  }
}
