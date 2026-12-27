package featurecat.lizzie.boss;

import featurecat.lizzie.practice.Puzzle;
import java.util.List;

/**
 * An offer of the Fox: a position of a real game and the move it would like the player to make.
 *
 * @param puzzle the position and what is right there
 * @param bait the move on offer: the one players of the rank like best
 * @param cost the points it loses, 0 when the offer is honest
 * @param punished what happens after it, the bait first; empty when it is honest
 */
public record Trick(Puzzle puzzle, int bait, double cost, List<String> punished) {
  public Trick {
    punished = List.copyOf(punished);
  }

  /** Whether the move on offer is a good one: now and then the Fox tells the truth. */
  public boolean isHonest() {
    return puzzle.right().contains(bait);
  }
}
