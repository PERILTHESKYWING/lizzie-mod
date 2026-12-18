package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DeeperSearchTest {
  @Test
  void anOpenSideIsReadFurtherOnlyWhileItsPartnerLeavesThePositionUndecided() {
    // Attacker first open, defender first alive: the kill may still show.
    assertTrue(DeeperSearch.pairOpen(new double[] {0.1, 0.9}, 0));
    // Attacker first open, defender dead even when it moves first: settled whatever comes.
    assertFalse(DeeperSearch.pairOpen(new double[] {0.1, -0.9}, 0));
    // Defender first open, attacker first kills: the life may still show.
    assertTrue(DeeperSearch.pairOpen(new double[] {-0.9, 0.2}, 1));
    // Defender first open, the defender lives even with the attacker first: settled.
    assertFalse(DeeperSearch.pairOpen(new double[] {0.9, 0.2}, 1));
    // A clear side needs nothing more.
    assertFalse(DeeperSearch.pairOpen(new double[] {-0.9, 0.9}, 0));
    assertFalse(DeeperSearch.pairOpen(new double[] {-0.9, 0.9}, 1));
    // Both open: each is read further.
    assertTrue(DeeperSearch.pairOpen(new double[] {0.0, 0.0}, 0));
    assertTrue(DeeperSearch.pairOpen(new double[] {0.0, 0.0}, 1));
  }
}
