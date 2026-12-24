package featurecat.lizzie.opponent;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OpponentBoardTest {
  @Test
  void namesPointsFromTheBottomLeftWithoutTheLetterI() {
    OpponentBoard board = TurnFixture.board("");

    assertArrayEquals(new int[] {0, 18}, board.point("A1"));
    assertArrayEquals(new int[] {15, 3}, board.point("Q16"));
    assertArrayEquals(new int[] {8, 9}, board.point("j10"));
    assertNull(board.point("pass"));
    assertNull(board.point("I5"));
    assertNull(board.point("A20"));
  }

  @Test
  void countsLinesFromTheNearestEdgeAndTheCorner() {
    OpponentBoard board = TurnFixture.board("");

    assertEquals(1, board.line(board.point("K1")));
    assertEquals(4, board.line(board.point("Q16")));
    assertEquals(3, board.line(board.point("C10")));
    assertEquals(10, board.cornerLine(board.point("C10")));
    assertEquals(3, board.cornerLine(board.point("C3")));
    assertEquals(10, board.line(board.point("K10")));
  }

  @Test
  void seesWhatStandsAroundAPoint() {
    // Black to play, so White is the player.
    OpponentBoard board = TurnFixture.board("W:D4 B:D6");

    assertEquals(1, board.touchesPlayer(board.point("D5")));
    assertEquals(1, board.touchesOwn(board.point("D5")));
    assertEquals(2, board.stepsToPlayer(board.point("E5")));
    assertEquals(4, board.stepsToOwn(board.point("F4")));
    assertEquals(OpponentBoard.FAR, TurnFixture.board("").stepsToPlayer(new int[] {3, 3}));
  }

  @Test
  void aCutStandsBetweenTwoChainsOfThePlayerWithHelpNearby() {
    assertTrue(splits("W:D4 W:E5 B:D6", "D5"), "the two stones are only diagonal");
    assertFalse(splits("W:D4 W:E4 W:E5 B:D6", "D5"), "E4 already joins them");
    assertFalse(splits("W:D4 W:E5", "D5"), "nobody helps the cut");
  }

  private static boolean splits(String stones, String point) {
    OpponentBoard board = TurnFixture.board(stones);
    return board.splitsPlayer(board.point(point));
  }
}
