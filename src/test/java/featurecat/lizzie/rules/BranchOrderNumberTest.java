package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Making a variation the main line, or moving it up or down, numbers its moves right. */
class BranchOrderNumberTest {
  /** Main line: a ko that Black retakes at move 11. Variation: stones set up after move 8. */
  private static final String GAME =
      "(;SZ[9];B[ba];W[ca];B[ab];W[db];B[bc];W[cc];B[cb](;W[bb];B[ii];W[ih];B[cb])"
          + "(;W[hh];AW[aa]AB[hg];B[hc];W[gc]))";

  private RulesLayerTestHarness env;
  private Board board;

  @BeforeEach
  void open() throws Exception {
    env = RulesLayerTestHarness.open(9);
    Lizzie.leelaz = null;
    assertTrue(SGFParser.loadFromString(GAME));
    board = env.board();
  }

  @AfterEach
  void close() throws Exception {
    CountDownLatch done = new CountDownLatch(1);
    board.setMovelistAll(done::countDown);
    assertTrue(done.await(10, TimeUnit.SECONDS));
    env.close();
  }

  @Test
  void setUpStonesDoNotCountAsAMoveInTheNewMainLine() {
    board.goToMoveNumber(7);
    board.nextVariation(1);
    board.goToMoveNumber(9);

    while (board.setAsMainBranch()) {}

    assertEquals(9, board.getData().moveNumber);
    assertEquals(9, board.getData().moveMNNumber);
    assertEquals(9, numberAt("H7"));
    assertEquals(8, numberAt("H2"));
    assertEquals(0, numberAt("A9"), "set-up stones have no number");
    assertEquals(7, numberAt("C8"));
  }

  @Test
  void aRetakenKoKeepsTheNumberOfTheLastMoveThere() {
    board.goToMoveNumber(8);
    board.moveBranchDown();
    assertEquals(1, board.getHistory().getStart().childAtDepth(7).indexOfNode(node()));
    board.goToMoveNumber(11);
    assertEquals(11, numberAt("C8"));
    assertEquals(0, numberAt("B8"), "that stone was captured");

    board.goToMoveNumber(8);
    board.moveBranchUp();
    board.goToMoveNumber(11);
    assertEquals(11, numberAt("C8"));
    assertTrue(node().isMainTrunk());
  }

  private BoardHistoryNode node() {
    return board.getHistory().getCurrentHistoryNode();
  }

  private int numberAt(String point) {
    int[] at = Board.convertNameToCoordinates(point);
    return board.getData().moveNumberList[Board.getIndex(at[0], at[1])];
  }
}
