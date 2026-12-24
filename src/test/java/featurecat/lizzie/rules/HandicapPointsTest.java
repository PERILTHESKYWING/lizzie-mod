package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class HandicapPointsTest {
  @Test
  void aFullBoardUsesTheFourthLineAndASmallOneTheThird() {
    assertArrayEquals(new int[][] {{3, 15}, {15, 3}}, HandicapPoints.of(19, 19, 2));
    assertArrayEquals(new int[][] {{3, 9}, {9, 3}}, HandicapPoints.of(13, 13, 2));
    assertArrayEquals(new int[][] {{2, 6}, {6, 2}}, HandicapPoints.of(9, 9, 2));
  }

  @Test
  void everyCountGivesThatManyDifferentPoints() {
    for (int size : new int[] {9, 11, 13, 15, 17, 19, 21}) {
      for (int stones = 2; stones <= 9; stones++) {
        int[][] points = HandicapPoints.of(size, size, stones);
        assertEquals(stones, points.length, size + " " + stones);
        assertEquals(
            stones, Arrays.stream(points).map(Arrays::toString).collect(Collectors.toSet()).size());
      }
    }
  }

  @Test
  void evenBoardsTakeTheCornersOnlyAndTinyOnesNothing() {
    assertEquals(4, HandicapPoints.most(10, 10));
    assertEquals(4, HandicapPoints.most(7, 7));
    assertEquals(9, HandicapPoints.most(9, 9));
    assertEquals(0, HandicapPoints.most(5, 5));
    assertEquals(0, HandicapPoints.of(10, 10, 5).length);
    assertEquals(0, HandicapPoints.of(19, 19, 1).length);
  }
}
