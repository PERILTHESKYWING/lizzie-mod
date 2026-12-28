package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GoPosition;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DragonSpineTest {
  private static int at(int x, int y) {
    return y * 19 + x;
  }

  @Test
  void theSpineRunsThroughTheGroupToTheOpenEnd() {
    GoPosition position = new GoPosition(19, 19);
    Set<Integer> group =
        Set.of(at(0, 3), at(1, 3), at(2, 3), at(3, 3), at(4, 4), at(5, 5), at(2, 4));
    for (int p : group) position.play(p, GoPosition.WHITE);
    List<Integer> spine = DragonSpine.of(position, group).spine();
    assertEquals(at(0, 3), spine.get(0), "the tail is at the edge");
    assertEquals(at(5, 5), spine.get(spine.size() - 1), "the head looks to the middle");
    assertTrue(group.containsAll(spine));
  }

  @Test
  void oneStoneIsItsOwnSpine() {
    GoPosition position = new GoPosition(19, 19);
    position.play(at(3, 3), GoPosition.BLACK);
    assertEquals(List.of(at(3, 3)), DragonSpine.of(position, Set.of(at(3, 3))).spine());
  }
}
