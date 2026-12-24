package featurecat.lizzie.opponent;

import featurecat.lizzie.rules.Stone;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * A position as {@link OpponentStyle}s look at it: where a point lies and what stands around it.
 * Stones are indexed as in {@code BoardData.stones}, column by column.
 */
public final class OpponentBoard {
  private static final String COLUMNS = "ABCDEFGHJKLMNOPQRSTUVWXYZ";
  private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

  /** Farther than any stone on a board. */
  public static final int FAR = 99;

  private final int width;
  private final int height;
  private final Stone[] stones;
  private final boolean blackToPlay;
  private final int moveNumber;

  public OpponentBoard(int width, int height, Stone[] stones, boolean blackToPlay, int moveNumber) {
    this.width = width;
    this.height = height;
    this.stones = stones.clone();
    this.blackToPlay = blackToPlay;
    this.moveNumber = moveNumber;
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  /** Whether the AI has Black. */
  public boolean blackToPlay() {
    return blackToPlay;
  }

  /** What stands on a point, counted from the top left. */
  public Stone stone(int x, int y) {
    return at(x, y);
  }

  /** The point a name such as "Q16" stands for as {x, y} from the top left, or null. */
  public int[] point(String move) {
    if (move == null || move.length() < 2) {
      return null;
    }
    int x = COLUMNS.indexOf(Character.toUpperCase(move.charAt(0)));
    int row;
    try {
      row = Integer.parseInt(move.substring(1).trim());
    } catch (NumberFormatException e) {
      return null;
    }
    int y = height - row;
    return inside(x, y) ? new int[] {x, y} : null;
  }

  /** Stones the players have put down, or lifted, for 19x19: small boards are further along. */
  public double progress() {
    return moveNumber * 361.0 / Math.max(1, width * height);
  }

  /** The line a point is on, counted from the nearest edge: 1 for the edge itself. */
  public int line(int[] point) {
    return 1
        + Math.min(
            Math.min(point[0], width - 1 - point[0]), Math.min(point[1], height - 1 - point[1]));
  }

  /** The line counted from the second-nearest side: how far from the corner a point is. */
  public int cornerLine(int[] point) {
    return 1
        + Math.max(
            Math.min(point[0], width - 1 - point[0]), Math.min(point[1], height - 1 - point[1]));
  }

  /** The number of the player's stones right next to {@code point}. */
  public int touchesPlayer(int[] point) {
    return touching(point, player());
  }

  /** The number of the AI's own stones right next to {@code point}. */
  public int touchesOwn(int[] point) {
    return touching(point, own());
  }

  /** Steps along the lines to the nearest stone of the player, {@link #FAR} when there is none. */
  public int stepsToPlayer(int[] point) {
    return steps(point, player());
  }

  /** Steps along the lines to the nearest stone of the AI. */
  public int stepsToOwn(int[] point) {
    return steps(point, own());
  }

  /**
   * Whether a stone at {@code point} would push between two groups of the player: at least two
   * different chains stand around it, and a stone of the AI is near enough to help.
   */
  public boolean splitsPlayer(int[] point) {
    Set<Integer> chains = new HashSet<Integer>();
    for (int dx = -1; dx <= 1; dx++) {
      for (int dy = -1; dy <= 1; dy++) {
        int x = point[0] + dx;
        int y = point[1] + dy;
        if ((dx != 0 || dy != 0) && inside(x, y) && at(x, y) == player()) {
          chains.add(chain(x, y));
        }
      }
    }
    return chains.size() >= 2 && stepsToOwn(point) <= 2;
  }

  private Stone own() {
    return blackToPlay ? Stone.BLACK : Stone.WHITE;
  }

  private Stone player() {
    return blackToPlay ? Stone.WHITE : Stone.BLACK;
  }

  private int touching(int[] point, Stone color) {
    int count = 0;
    for (int[] side : SIDES) {
      int x = point[0] + side[0];
      int y = point[1] + side[1];
      if (inside(x, y) && at(x, y) == color) {
        count++;
      }
    }
    return count;
  }

  private int steps(int[] point, Stone color) {
    int nearest = FAR;
    for (int x = 0; x < width; x++) {
      for (int y = 0; y < height; y++) {
        if (at(x, y) == color) {
          nearest = Math.min(nearest, Math.abs(x - point[0]) + Math.abs(y - point[1]));
        }
      }
    }
    return nearest;
  }

  /** The smallest index of the chain a stone belongs to, which names the chain. */
  private int chain(int startX, int startY) {
    Stone color = at(startX, startY);
    Set<Integer> seen = new HashSet<Integer>();
    ArrayDeque<int[]> open = new ArrayDeque<int[]>();
    open.add(new int[] {startX, startY});
    seen.add(startX * height + startY);
    int smallest = Integer.MAX_VALUE;
    while (!open.isEmpty()) {
      int[] stone = open.poll();
      smallest = Math.min(smallest, stone[0] * height + stone[1]);
      for (int[] side : SIDES) {
        int x = stone[0] + side[0];
        int y = stone[1] + side[1];
        if (inside(x, y) && at(x, y) == color && seen.add(x * height + y)) {
          open.add(new int[] {x, y});
        }
      }
    }
    return smallest;
  }

  private boolean inside(int x, int y) {
    return x >= 0 && y >= 0 && x < width && y < height;
  }

  private Stone at(int x, int y) {
    return stones[x * height + y];
  }
}
