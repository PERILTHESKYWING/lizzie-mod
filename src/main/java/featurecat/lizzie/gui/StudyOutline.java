package featurecat.lizzie.gui;

import java.awt.Shape;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The line around some points of the board, with every corner rounded, inner ones too. */
final class StudyOutline {
  /** The radius of a corner, in squares. */
  private static final double ROUND = 0.36;

  private record Corner(int x, int y) {}

  private StudyOutline() {}

  /**
   * The squares of {@code points} as one shape.
   *
   * @param columns the board's width in points
   * @param left where the squares of the first column begin
   * @param top where the squares of the first row begin
   */
  static Shape of(
      Collection<Integer> points,
      int columns,
      double left,
      double top,
      double across,
      double down) {
    Path2D path = new Path2D.Double(Path2D.WIND_EVEN_ODD);
    for (List<Corner> loop : loops(points, columns)) {
      int size = loop.size();
      for (int i = 0; i < size; i++) {
        Corner before = loop.get((i + size - 1) % size);
        Corner at = loop.get(i);
        Corner after = loop.get((i + 1) % size);
        double x = left + at.x() * across;
        double y = top + at.y() * down;
        double inX = x + Integer.signum(before.x() - at.x()) * ROUND * across;
        double inY = y + Integer.signum(before.y() - at.y()) * ROUND * down;
        if (i == 0) path.moveTo(inX, inY);
        else path.lineTo(inX, inY);
        path.quadTo(
            x,
            y,
            x + Integer.signum(after.x() - at.x()) * ROUND * across,
            y + Integer.signum(after.y() - at.y()) * ROUND * down);
      }
      path.closePath();
    }
    return path;
  }

  /** The corners of each closed line around the squares, in the order of the line. */
  private static List<List<Corner>> loops(Collection<Integer> points, int columns) {
    Set<Integer> inside = new HashSet<>(points);
    // The sides of the squares that have no neighbour there, going round each square clockwise.
    Map<Corner, List<Corner>> sides = new LinkedHashMap<>();
    for (int point : inside) {
      int x = point % columns;
      int y = point / columns;
      if (!inside.contains(point - columns)) side(sides, x, y, x + 1, y);
      if (x == columns - 1 || !inside.contains(point + 1)) side(sides, x + 1, y, x + 1, y + 1);
      if (!inside.contains(point + columns)) side(sides, x + 1, y + 1, x, y + 1);
      if (x == 0 || !inside.contains(point - 1)) side(sides, x, y + 1, x, y);
    }
    List<List<Corner>> loops = new ArrayList<>();
    while (!sides.isEmpty()) {
      // A corner that only one line goes through, so that coming back to it ends the line.
      Corner start =
          sides.keySet().stream()
              .filter(c -> sides.get(c).size() == 1)
              .findFirst()
              .orElseGet(() -> sides.keySet().iterator().next());
      List<Corner> line = new ArrayList<>(List.of(start));
      Corner from = start;
      Corner at = take(sides, start, null);
      while (!at.equals(start)) {
        line.add(at);
        Corner next = take(sides, at, from);
        from = at;
        at = next;
      }
      loops.add(turns(line));
    }
    return loops;
  }

  /** The points where the closed line turns. */
  private static List<Corner> turns(List<Corner> line) {
    List<Corner> turns = new ArrayList<>();
    int size = line.size();
    for (int i = 0; i < size; i++) {
      Corner before = line.get((i + size - 1) % size);
      Corner after = line.get((i + 1) % size);
      if (before.x() != after.x() && before.y() != after.y()) turns.add(line.get(i));
    }
    return turns;
  }

  private static void side(Map<Corner, List<Corner>> sides, int x, int y, int toX, int toY) {
    sides.computeIfAbsent(new Corner(x, y), k -> new ArrayList<>()).add(new Corner(toX, toY));
  }

  /**
   * The next corner after {@code at}; where two squares only touch, the line stays with its own.
   */
  private static Corner take(Map<Corner, List<Corner>> sides, Corner at, Corner from) {
    List<Corner> ways = sides.get(at);
    int way = 0;
    for (int i = 0; from != null && i < ways.size(); i++) {
      int dx = at.x() - from.x();
      int dy = at.y() - from.y();
      boolean clockwise = ways.get(i).x() - at.x() == -dy && ways.get(i).y() - at.y() == dx;
      if (clockwise) way = i;
    }
    Corner next = ways.remove(way);
    if (ways.isEmpty()) sides.remove(at);
    return next;
  }
}
