package featurecat.lizzie.study;

import java.util.ArrayList;
import java.util.List;

/**
 * The part of a line worth showing: a search goes on elsewhere once a fight is settled, and those
 * moves only confuse.
 */
public final class LocalLine {
  /** A move farther than this from all before it starts something else. */
  private static final int NEAR = 5;

  private LocalLine() {}

  /**
   * The first two moves wherever they are, since an answer far away can be the point, and what
   * follows as long as each move is near one before it.
   */
  public static List<String> of(List<String> line, int width, int height, int most) {
    List<Integer> points = new ArrayList<>();
    for (String move : line.subList(0, Math.min(most, line.size()))) {
      int point = StudyQuery.point(move, width, height);
      boolean near = points.stream().anyMatch(p -> Region.isNear(p, point, width, NEAR));
      if (point < 0 || points.size() >= 2 && !near) break;
      points.add(point);
    }
    return List.copyOf(line.subList(0, points.size()));
  }
}
