package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GoPosition;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * A big group as a dragon: the longest way through its stones is the spine, from the tail to the
 * head, and the head is at the end with more open ground around it, for that is where it can still
 * run.
 *
 * @param spine the points of the spine from the tail to the head, at least one
 */
public record DragonSpine(int columns, List<Integer> spine) {
  /** How far around an end the open ground is counted. */
  private static final int AROUND = 3;

  public DragonSpine {
    spine = List.copyOf(spine);
  }

  /**
   * @param stones the points of the group, at least one
   */
  public static DragonSpine of(GoPosition position, Set<Integer> stones) {
    int columns = position.width();
    int[] points = stones.stream().mapToInt(Integer::intValue).sorted().toArray();
    if (points.length == 0) throw new IllegalArgumentException("A dragon without stones");
    int[] from = new int[points.length];
    int one = farthest(points, columns, 0, from);
    int other = farthest(points, columns, one, from);
    List<Integer> spine = new ArrayList<>();
    for (int i = other; i >= 0; i = from[i]) spine.add(points[i]);
    // The list runs from the other end to this one now; the head has to be last.
    int first = spine.get(0);
    int last = spine.get(spine.size() - 1);
    if (open(position, first) > open(position, last)) Collections.reverse(spine);
    return new DragonSpine(columns, spine);
  }

  /**
   * The stone that takes longest to reach from {@code start}. Steps between touching stones are
   * short and jumps long, so the way follows the body.
   */
  private static int farthest(int[] points, int columns, int start, int[] from) {
    double[] way = new double[points.length];
    Arrays.fill(way, Double.POSITIVE_INFINITY);
    Arrays.fill(from, -1);
    way[start] = 0;
    Deque<Integer> open = new ArrayDeque<>();
    open.add(start);
    while (!open.isEmpty()) {
      int at = open.poll();
      for (int next = 0; next < points.length; next++) {
        if (next == at) continue;
        double step = step(points[at], points[next], columns);
        if (way[at] + step >= way[next] - 1e-9) continue;
        way[next] = way[at] + step;
        from[next] = at;
        open.add(next);
      }
    }
    int best = start;
    for (int i = 0; i < points.length; i++) if (way[i] > way[best]) best = i;
    return best;
  }

  /** The cost of a step: the square of its length, so that many short ones beat a long one. */
  private static double step(int a, int b, int columns) {
    double dx = a % columns - b % columns;
    double dy = a / columns - b / columns;
    return dx * dx + dy * dy;
  }

  private static int open(GoPosition position, int point) {
    int columns = position.width();
    int free = 0;
    for (int dy = -AROUND; dy <= AROUND; dy++) {
      for (int dx = -AROUND; dx <= AROUND; dx++) {
        int x = point % columns + dx;
        int y = point / columns + dy;
        if (x < 0 || y < 0 || x >= columns || y >= position.height()) continue;
        if (position.get(y * columns + x) == GoPosition.EMPTY) free++;
      }
    }
    return free;
  }
}
