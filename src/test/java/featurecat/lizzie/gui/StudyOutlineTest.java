package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Shape;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StudyOutlineTest {
  private static final int SIZE = 6;

  /** The points marked # in a 6x6 board, outlined with squares of 10 by 10. */
  private static Shape outline(String... rows) {
    return StudyOutline.of(points(rows), SIZE, 0, 0, 10, 10);
  }

  private static List<Integer> points(String... rows) {
    List<Integer> points = new ArrayList<>();
    for (int y = 0; y < rows.length; y++) {
      for (int x = 0; x < rows[y].length(); x++) {
        if (rows[y].charAt(x) == '#') points.add(y * SIZE + x);
      }
    }
    return points;
  }

  private static int lines(Shape shape) {
    int lines = 0;
    for (PathIterator i = shape.getPathIterator(null); !i.isDone(); i.next()) {
      if (i.currentSegment(new double[6]) == PathIterator.SEG_CLOSE) lines++;
    }
    return lines;
  }

  private static void covers(String... rows) {
    Shape shape = outline(rows);
    List<Integer> points = points(rows);
    for (int p = 0; p < SIZE * SIZE; p++) {
      assertEquals(
          points.contains(p), shape.contains(p % SIZE * 10 + 5, p / SIZE * 10 + 5), "point " + p);
    }
  }

  @Test
  void neighboursBecomeOneShapeWithoutHoles() {
    Shape square = outline("##", "##");
    assertEquals(1, lines(square));
    assertTrue(square.contains(10, 10), "nothing is left out where four squares meet");
    assertTrue(square.contains(10, 0.5), "nor along the side");
    assertFalse(square.contains(0.5, 0.5), "the corners are round");
  }

  @Test
  void everyPointIsInsideAndNoOther() {
    covers("######", "#....#", "#.##.#", "#.##.#", "#....#", "######");
    covers(".#.#.#", "#.#.#.", ".#.#.#");
    covers("#....#", "##...#", ".#...#", "", "..###.", "..#.#.");
  }

  @Test
  void squaresThatOnlyTouchStayApartAndHolesAreKept() {
    assertEquals(2, lines(outline("#.", ".#")));
    assertEquals(2, lines(outline("###", "#.#", "###")));
    assertEquals(2, lines(outline("#....#", "#....#")), "the edges of the board do not join");
  }

  @Test
  void nothingIsAnEmptyShape() {
    assertTrue(outline().getBounds().isEmpty());
  }
}
