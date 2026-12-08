package featurecat.lizzie.training;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Chooses the blunders a Grill Me round asks about. */
public final class GrillPicker {
  /** Whose blunders a round asks about. */
  public enum Side {
    BLACK,
    WHITE,
    BOTH;

    public boolean allows(boolean black) {
      return this == BOTH || (this == BLACK) == black;
    }
  }

  /**
   * A round asks about at most this many blunders: enough for a whole game's main mistakes, few
   * enough to finish in one sitting.
   */
  public static final int MAX_PUZZLES = 20;

  private GrillPicker() {}

  /**
   * The blunders of {@code side} among {@code blunders} (the game's problem list), in the order
   * they were played. When there are more than {@link #MAX_PUZZLES}, the biggest are kept.
   */
  public static List<GrillPuzzle> pick(Collection<GrillPuzzle> blunders, Side side) {
    Map<Integer, GrillPuzzle> byMove = new LinkedHashMap<>();
    for (GrillPuzzle puzzle : blunders) {
      if (puzzle != null
          && side.allows(puzzle.black())
          && puzzle.moveNumber() > 0
          && puzzle.gameMove() != null
          && !puzzle.gameMove().isBlank()
          && Double.isFinite(puzzle.gameWinrateLoss())
          && puzzle.gameWinrateLoss() > 0) {
        byMove.merge(
            puzzle.moveNumber(),
            puzzle,
            (a, b) -> a.gameWinrateLoss() >= b.gameWinrateLoss() ? a : b);
      }
    }
    List<GrillPuzzle> picked = new ArrayList<>(byMove.values());
    picked.sort(
        Comparator.comparingDouble(GrillPuzzle::gameWinrateLoss)
            .reversed()
            .thenComparingInt(GrillPuzzle::moveNumber));
    if (picked.size() > MAX_PUZZLES) {
      picked = new ArrayList<>(picked.subList(0, MAX_PUZZLES));
    }
    picked.sort(Comparator.comparingInt(GrillPuzzle::moveNumber));
    return picked;
  }

  /** How many blunders {@link #pick} would choose for {@code side}. */
  public static int count(Collection<GrillPuzzle> blunders, Side side) {
    return pick(blunders, side).size();
  }
}
