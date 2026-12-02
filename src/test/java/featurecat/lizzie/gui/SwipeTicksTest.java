package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class SwipeTicksTest {
  private static boolean[] state(SwipeTicks t) {
    boolean[] b = new boolean[t.size()];
    for (int i = 0; i < b.length; i++) b[i] = t.ticked(i);
    return b;
  }

  @Test
  void aClickFlipsOneRow() {
    SwipeTicks t = new SwipeTicks(new boolean[] {false, true, false});
    t.press(1);
    t.release();
    t.press(2);
    t.release();
    assertArrayEquals(new boolean[] {false, false, true}, state(t));
  }

  @Test
  void swipingGivesEveryRowPassedTheStateOfTheFirstEvenWhenRowsAreSkipped() {
    SwipeTicks t = new SwipeTicks(new boolean[] {false, true, false, false, true, false});
    t.press(0); // unticked, so the swipe ticks
    t.drag(1);
    t.drag(4); // fast movement: rows 2 and 3 were never reported
    t.release();
    assertArrayEquals(new boolean[] {true, true, true, true, true, false}, state(t));

    t.press(3); // ticked, so the swipe unticks, also upwards
    t.drag(1);
    t.release();
    assertArrayEquals(new boolean[] {true, false, false, false, true, false}, state(t));
    assertFalse(t.swiping());
  }

  @Test
  void movingWithoutPressingChangesNothing() {
    SwipeTicks t = new SwipeTicks(new boolean[] {false, false});
    t.drag(1);
    t.press(-1);
    t.drag(0);
    assertArrayEquals(new boolean[] {false, false}, state(t));
  }
}
