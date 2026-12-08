package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GrillPickerTest {
  private static GrillPuzzle blunder(int move, boolean black, double loss) {
    return new GrillPuzzle(move, black, "D4", loss, Double.NaN);
  }

  @Test
  void picksTheChosenPlayersBlundersInGameOrder() {
    List<GrillPuzzle> blunders =
        List.of(blunder(90, true, 30), blunder(41, false, 12), blunder(15, true, 11));
    List<GrillPuzzle> black = GrillPicker.pick(blunders, GrillPicker.Side.BLACK);
    assertEquals(List.of(15, 90), black.stream().map(GrillPuzzle::moveNumber).toList());
    assertEquals(1, GrillPicker.count(blunders, GrillPicker.Side.WHITE));
    assertEquals(3, GrillPicker.count(blunders, GrillPicker.Side.BOTH));
  }

  @Test
  void keepsTheBiggestWhenThereAreTooMany() {
    List<GrillPuzzle> blunders = new ArrayList<>();
    for (int move = 1; move <= GrillPicker.MAX_PUZZLES + 5; move++) {
      blunders.add(blunder(move, true, move));
    }
    List<GrillPuzzle> picked = GrillPicker.pick(blunders, GrillPicker.Side.BOTH);
    assertEquals(GrillPicker.MAX_PUZZLES, picked.size());
    assertEquals(6, picked.get(0).moveNumber(), "the five smallest are left out");
    assertEquals(GrillPicker.MAX_PUZZLES + 5, picked.get(picked.size() - 1).moveNumber());
  }

  @Test
  void skipsEntriesWithoutALossOrMove() {
    List<GrillPuzzle> blunders =
        List.of(
            blunder(3, true, 0),
            blunder(5, true, Double.NaN),
            new GrillPuzzle(7, true, " ", 20, 1),
            blunder(9, true, 20),
            blunder(9, true, 25));
    List<GrillPuzzle> picked = GrillPicker.pick(blunders, GrillPicker.Side.BLACK);
    assertEquals(1, picked.size());
    assertEquals(25, picked.get(0).gameWinrateLoss(), "one puzzle per move, the bigger loss");
  }
}
