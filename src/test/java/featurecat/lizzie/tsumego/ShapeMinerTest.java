package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ShapeMinerTest {
  private static final int S = ShapeMiner.SIZE;

  /** A sample line as problem lists show it: the top-right corner, rows joined by '/'. */
  private static byte[] sample(String... rows) {
    return ShapeMiner.parseSamples(List.of(String.join("/", rows))).get(0);
  }

  // White is shut in at the top right by a loose black wall (a one-space jump at the side and a
  // first-line gap); a black stone stands inside and a stray black stone stands far outside.
  private static final String[] SHUT_IN = {
    "...X......",
    "...X.OO...",
    "..X..O.X..",
    "...X...O..",
    "..X..O..X.",
    "...XX...X.",
    ".....XXX..",
    "..........",
    "......X...",
    ".........."
  };

  @Test
  void keepsTheWallAndClearsTheShutInColourAndTheStonesInside() {
    List<ShapeMiner.Start> walls = ShapeMiner.walls(List.of(sample(SHUT_IN)), 0);
    assertEquals(1, walls.size());
    ShapeMiner.Start start = walls.get(0);
    assertEquals(TsumegoPosition.BLACK, start.attacker);
    assertEquals(5, start.defenderStones);
    assertEquals(1, start.insideAttackerStones);
    // Corner at the top left after reading: list column gx is board x = 9 - gx.
    assertEquals(TsumegoPosition.BLACK, start.stones[0 * S + 6], "wall stone stays");
    assertEquals(TsumegoPosition.BLACK, start.stones[6 * S + 2], "wall stone stays");
    assertEquals(TsumegoPosition.EMPTY, start.stones[2 * S + 2], "inside stone is cleared");
    assertEquals(TsumegoPosition.EMPTY, start.stones[1 * S + 4], "defender is cleared");
    assertEquals(0, ShapeMiner.count(start.stones, TsumegoPosition.WHITE, null));
    assertTrue(start.region[2 * S + 2], "the new inside may use the cleared point");
    assertTrue(start.region[0], "the corner is inside");
    assertFalse(start.region[9 * S + 9], "outside the wall is not");
  }

  @Test
  void keepsTheDefendersStonesAgainstTheWallAsTheGroupsOutline() {
    byte[] lined =
        sample(
            "...X......",
            "...XO.O...",
            "..X..O.X..",
            "...XO..O..",
            "..X..O..X.",
            "...XX...X.",
            ".....XXX..",
            "..........",
            "..........",
            "..........");
    ShapeMiner.Start start = ShapeMiner.walls(List.of(lined), 0).get(0);
    // (5, 1) and (5, 3) touch the wall at x = 6: kept; the stones inside are cleared.
    assertEquals(TsumegoPosition.WHITE, start.stones[1 * S + 5]);
    assertEquals(TsumegoPosition.WHITE, start.stones[3 * S + 5]);
    assertTrue(start.lining[1 * S + 5]);
    assertEquals(TsumegoPosition.EMPTY, start.stones[1 * S + 3]);
    assertEquals(TsumegoPosition.EMPTY, start.stones[4 * S + 4]);
    assertEquals(2, ShapeMiner.count(start.stones, TsumegoPosition.WHITE, null));
    assertEquals(6, start.defenderStones);
  }

  @Test
  void aStoneWithoutANeighbourDiagonalOrOneSpaceJumpIsAStray() {
    byte[] b = new byte[S * S];
    b[0] = TsumegoPosition.WHITE;
    b[2] = TsumegoPosition.WHITE; // one-space jump from (0, 0)
    b[S + 3] = TsumegoPosition.WHITE; // diagonal to (2, 0)
    assertTrue(ShapeMiner.compact(b, TsumegoPosition.WHITE));
    b[3 * S + 5] = TsumegoPosition.WHITE; // a knight's move away: stray
    assertFalse(ShapeMiner.compact(b, TsumegoPosition.WHITE));
    b[3 * S + 5] = TsumegoPosition.EMPTY;
    b[1] = TsumegoPosition.BLACK; // the jump's point taken: (0, 0) is cut off
    assertFalse(ShapeMiner.compact(b, TsumegoPosition.WHITE));
  }

  @Test
  void skipsSamplesWhereNeitherColourIsShutIn() {
    byte[] open =
        sample(
            "..........",
            "......O...",
            "..........",
            "...X......",
            "..........",
            "..........",
            "..........",
            "..........",
            "..........",
            "..........");
    assertTrue(ShapeMiner.walls(List.of(open), 0).isEmpty());
  }

  @Test
  void withoutSamplesTheCreatorsSketchesGiveShutInWalls() {
    List<ShapeMiner.Start> walls = HuntLibrary.sketchedWalls(new Random(7));
    assertFalse(walls.isEmpty());
    for (ShapeMiner.Start start : walls) {
      assertTrue(ShapeMiner.count(start.stones, start.attacker, null) > 0);
    }
  }

  @Test
  void skipsRoomsSmallerThanAsked() {
    assertTrue(ShapeMiner.walls(List.of(sample(SHUT_IN)), 40).isEmpty());
  }
}
