package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GradingOrderTest {
  @Test
  void eachPlayerGetsAGameInTurnSoTheBusiestPlayerDoesNotGoFirstForEverything() {
    // Shin played games 1-6 (newest first) against different people; Park and Yen one each.
    Map<Integer, List<String>> players =
        Map.of(
            1, List.of("shin", "a"),
            2, List.of("shin", "b"),
            3, List.of("shin", "c"),
            4, List.of("shin", "d"),
            5, List.of("park", "shin"),
            6, List.of("yen", "shin"),
            7, List.of(),
            8, List.of("park", "yen"));

    List<Integer> order = GradingOrder.byPlayer(List.of(1, 2, 3, 4, 5, 6, 7, 8), players::get);

    // Round 1: shin 1 (also a's), b 2, c 3, d 4, park 5, yen 6; then shin's and park's next.
    assertEquals(List.of(1, 2, 3, 4, 5, 6, 8, 7), order);
    List<Integer> busy =
        GradingOrder.byPlayer(
            List.of(1, 2, 3, 4, 8),
            Map.of(
                    1, List.of("shin", "x"),
                    2, List.of("shin", "x"),
                    3, List.of("shin", "x"),
                    4, List.of("shin", "x"),
                    8, List.of("park", "yen"))
                ::get);
    // Two players who met four times take two of their games a round; Park and Yen come next.
    assertEquals(List.of(1, 2, 8, 3, 4), busy);
  }
}
