package featurecat.lizzie.proverbs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import featurecat.lizzie.explorer.GoPosition;
import org.junit.jupiter.api.Test;

/**
 * Diagrams: X the player's stones, O the opponent's, L the opponent's last move, p the move played,
 * * the better one, . empty. A diagram's first row and column are the board's edge.
 */
class ShapeTest {
  private static final int FAR = 18 * 19 + 18;

  private static Shape shape(int number, String... rows) {
    return shape(number, false, false, rows);
  }

  private static Shape shape(int number, boolean white, boolean turned, String... rows) {
    GoPosition board = new GoPosition(19, 19);
    int played = FAR;
    int best = FAR;
    int last = -1;
    for (int j = 0; j < rows.length; j++) {
      String row = rows[j].replace(" ", "");
      for (int i = 0; i < row.length(); i++) {
        int x = turned ? 18 - j : i;
        int y = turned ? i : j;
        int point = y * 19 + x;
        switch (row.charAt(i)) {
          case 'X' -> board.setStone(point, white ? GoPosition.WHITE : GoPosition.BLACK);
          case 'O', 'L' -> board.setStone(point, white ? GoPosition.BLACK : GoPosition.WHITE);
          case 'p' -> played = point;
          case '*' -> best = point;
          default -> {}
        }
        if (row.charAt(i) == 'L') last = point;
      }
    }
    board.setBlackToMove(!white);
    return new Shape(board, played, best, last, -1, number);
  }

  /** The proverb is the first to fit, whichever way the board is turned and for both colours. */
  private static void fits(Proverb proverb, int number, String... rows) {
    assertEquals(proverb, Proverb.of(shape(number, rows)));
    assertEquals(proverb, Proverb.of(shape(number, true, true, rows)), "turned, for White");
  }

  @Test
  void aThreeThreeInvasionIsBlockedOnTheWiderSide() {
    fits(
        Proverb.WIDER_SIDE,
        20,
        ". . . . . .", //
        ". . . . . .",
        ". . L * . .",
        ". . p X . .");
  }

  @Test
  void aPeekWhereACutWouldDo() {
    fits(
        Proverb.PEEK_OR_CUT,
        60,
        ". . . . . . . .",
        ". . . . . . . .",
        ". . . . . . . .",
        ". . . . O . . .",
        ". . . p * X . .",
        ". . . . O . . .",
        ". . . . . X . .");
  }

  @Test
  void aPeekIsConnected() {
    fits(
        Proverb.CONNECT_PEEK,
        60,
        ". . . . . . . . . .",
        ". . . . . . . . . .",
        ". . . . . . . . . .",
        ". . . . X . . . . .",
        ". . . L * . . . . .",
        ". . . . X . . . p .");
  }

  @Test
  void aCrosscutIsExtended() {
    fits(
        Proverb.CROSSCUT,
        40,
        ". . . . . . . .",
        ". . . . . . . .",
        ". . . . . . . .",
        ". . . p L X . .",
        ". . . * X O . .",
        ". . . . . . . .");
  }

  @Test
  void theCuttingStoneIsTaken() {
    fits(
        Proverb.CUTTING_STONES,
        80,
        ". . . . . . . . .",
        ". . . . . . . . .",
        ". . . . . X . . .",
        ". . . . X O X . .",
        ". . . . . * . . .",
        ". p . . . . . . .");
  }

  @Test
  void theHeadOfTwoAndOfThreeStones() {
    fits(
        Proverb.HEAD_OF_TWO,
        40,
        ". . . . . . .",
        ". . . . . . .",
        ". . . . . . p",
        ". . . . * . .",
        ". . . X O . .",
        ". . . X O . .",
        ". . . . . . .");
    fits(
        Proverb.HEAD_OF_THREE,
        40,
        ". . . . . . .",
        ". . . . . . .",
        ". . . . . . p",
        ". . . . * . .",
        ". . . X O . .",
        ". . . X O . .",
        ". . . X O . .",
        ". . . . . . .");
  }

  @Test
  void theWaistOfTheKnightsMove() {
    fits(
        Proverb.WAIST,
        60,
        ". . . . . . . .",
        ". . . . . . . .",
        ". . . . O . . .",
        ". . . . * . . .",
        ". . . . . O . .",
        ". . . . . . . .",
        ". . . p . . . .");
  }

  @Test
  void theOneTwoPoint() {
    fits(
        Proverb.ONE_TWO,
        150,
        ". * . . . .", //
        ". . p O . .",
        "O O O . . .");
  }

  @Test
  void aContactPlayIsAnsweredWithAHane() {
    fits(
        Proverb.HANE_AGAINST_CONTACT,
        40,
        ". . . . . . . .",
        ". . . . . . . .",
        ". . . . . . . .",
        ". . . . * . . .",
        ". . . X L . . .",
        ". . . p . . . .");
  }

  @Test
  void theEmptyTriangle() {
    fits(
        Proverb.EMPTY_TRIANGLE,
        60,
        ". . . . . . . .",
        ". . . . . . . .",
        ". . . . X . . .",
        ". . . p X O . .",
        ". . * . . O . .");
  }

  @Test
  void anAtariWithoutAThought() {
    fits(
        Proverb.ATARI,
        60,
        ". . . . . . . . . .",
        ". . . . . . . . . .",
        ". . . . X . . . . .",
        ". . . X O p . . . .",
        ". . . . . . . . . .",
        ". . . . . . . . . *");
  }

  @Test
  void smallThingsAreGivenUp() {
    fits(
        Proverb.GIVE_UP_SMALL,
        60,
        ". . . . . . . . . . . .",
        ". . . . . . . . . . . .",
        ". . . O O . . . . . . .",
        ". . O X X p . . . . . *",
        ". . . O O . . . . . . .");
  }

  @Test
  void pushingFromBehind() {
    fits(
        Proverb.PUSH_FROM_BEHIND,
        60,
        ". . . . . . . . . . .",
        ". . . . . . . . . . .",
        ". . . . . . . . . . .",
        ". . . . X X p . . . .",
        ". . . . O O O . . . .",
        ". . . . . . . . . . .",
        ". . . . . . . . . . *");
  }

  @Test
  void theLineOfDefeat() {
    fits(
        Proverb.SECOND_LINE,
        60,
        ". . . . . . . . . .",
        ". . . X p . . . . .",
        ". . . O O . . . . *");
  }

  @Test
  void cornersComeFirst() {
    fits(
        Proverb.CORNERS_FIRST,
        9,
        ". . . . . . . . . .",
        ". . . . . . . . . .",
        ". . . . . . . . . p",
        ". . . * . . . . . .");
  }

  @Test
  void urgentComesBeforeBig() {
    fits(
        Proverb.URGENT_FIRST,
        30,
        ". . . . . . . . . . . . . . .",
        ". . . . . . . . . . . . . . .",
        ". . . O . L . . . . . . . p .",
        ". . . . . . . . . . . . . . .",
        ". . . . X . * . . . . . . . .");
  }

  @Test
  void theOpponentIsNotFollowed() {
    fits(
        Proverb.DONT_FOLLOW,
        90,
        ". . . . . . . . . . . . . . .",
        ". . . . . . . . . . . . . . .",
        ". . . p . L . . . . . . . . .",
        ". . . . . . . . . . . . . . *");
  }

  @Test
  void theOneSpaceJump() {
    fits(
        Proverb.ONE_SPACE_JUMP,
        40,
        ". . . . . . . . . .",
        ". . . . . . . . . .",
        ". . . . X . . . . .",
        ". . . . . . . . . .",
        ". . . . * . . . . .",
        ". . . . . . p . . .");
  }

  @Test
  void theOpponentsPoint() {
    GoPosition board = new GoPosition(19, 19);
    board.setBlackToMove(true);
    assertEquals(Proverb.SAME_POINT, Proverb.of(new Shape(board, 40, 200, -1, 200, 100)));
    assertNull(Proverb.of(new Shape(board, 40, 200, -1, 201, 100)));
  }

  @Test
  void whatDoesNotFitIsNotSaid() {
    // Connected stones cannot be cut, so there is nothing to connect.
    assertFalse(
        Proverb.CONNECT_PEEK.fits(
            shape(
                60,
                ". . . . . . . . . .",
                ". . . . . . . . . .",
                ". . . . X X . . . .",
                ". . . L * X . . . .",
                ". . . . X X . . . p")));
    // The empty triangle that is KataGo's own kind of move here.
    assertFalse(
        Proverb.EMPTY_TRIANGLE.fits(
            shape(
                60,
                ". . . . . . . .",
                ". . . . . . . .",
                ". . . * X . . .",
                ". . . p X O . .",
                ". . . . . O . .")));
    // Late in the game the second line is where the points are.
    assertFalse(
        Proverb.SECOND_LINE.fits(
            shape(200, ". . . . . . . . . .", ". . . X p . . . . .", ". . . O O . . . . *")));
  }
}
