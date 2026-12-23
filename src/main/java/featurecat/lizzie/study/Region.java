package featurecat.lizzie.study;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Points of the board that belong together, such as the area a move fights for.
 *
 * @param points the points, row by row from the top left
 * @param sum what they are worth together
 */
public record Region(List<Integer> points, double sum) {
  public Region {
    points = List.copyOf(points);
  }

  public boolean isEmpty() {
    return points.isEmpty();
  }

  public boolean contains(int point) {
    return points.contains(point);
  }

  /** The point of the region nearest to its middle. */
  public int middle(int width) {
    double x = points.stream().mapToInt(p -> p % width).average().orElse(0);
    double y = points.stream().mapToInt(p -> p / width).average().orElse(0);
    int best = points.get(0);
    double least = Double.MAX_VALUE;
    for (int point : points) {
      double far = Math.hypot(point % width - x, point / width - y);
      if (far < least) {
        least = far;
        best = point;
      }
    }
    return best;
  }

  /** The share of the smaller region's points the other one has too. */
  public double overlap(Region other) {
    if (isEmpty() || other.isEmpty()) return 0;
    long common = points.stream().filter(other::contains).count();
    return common / (double) Math.min(points.size(), other.points.size());
  }

  /**
   * The points around {@code from} whose value is at least {@code least}, each next to another one
   * or diagonal to it.
   */
  public static Region around(double[] values, int width, int from, double least) {
    boolean[] seen = new boolean[values.length];
    List<Integer> points = new ArrayList<>();
    double sum = 0;
    ArrayDeque<Integer> open = new ArrayDeque<>(near(from, width, values.length / width, 1));
    for (int point : open) seen[point] = true;
    while (!open.isEmpty()) {
      int point = open.poll();
      if (values[point] < least) continue;
      points.add(point);
      sum += values[point];
      for (int next : near(point, width, values.length / width, 1)) {
        if (seen[next]) continue;
        seen[next] = true;
        open.add(next);
      }
    }
    points.sort(null);
    return new Region(points, sum);
  }

  /**
   * Every area with values of at least {@code least} that is worth {@code worth}, biggest first.
   */
  public static List<Region> all(double[] values, int width, double least, double worth) {
    boolean[] used = new boolean[values.length];
    List<Region> regions = new ArrayList<>();
    for (int i = 0; i < values.length; i++) {
      if (used[i] || values[i] < least) continue;
      Region region = around(values, width, i, least);
      for (int point : region.points()) used[point] = true;
      if (region.sum() >= worth) regions.add(region);
    }
    regions.sort((a, b) -> Double.compare(b.sum(), a.sum()));
    return regions;
  }

  /** The points at most {@code distance} lines from {@code point}, itself included. */
  public static List<Integer> near(int point, int width, int height, int distance) {
    List<Integer> points = new ArrayList<>();
    int x = point % width;
    int y = point / width;
    for (int j = Math.max(0, y - distance); j <= Math.min(height - 1, y + distance); j++) {
      for (int i = Math.max(0, x - distance); i <= Math.min(width - 1, x + distance); i++) {
        points.add(j * width + i);
      }
    }
    return points;
  }

  /** Whether two points are at most {@code distance} lines apart. */
  public static boolean isNear(int a, int b, int width, int distance) {
    return Math.abs(a % width - b % width) <= distance
        && Math.abs(a / width - b / width) <= distance;
  }
}
