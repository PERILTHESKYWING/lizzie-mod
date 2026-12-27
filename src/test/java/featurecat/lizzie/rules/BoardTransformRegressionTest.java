package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.MoveData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Turning, mirroring and recolouring a game must keep all of the game. */
class BoardTransformRegressionTest {
  private static final String HANDICAP_GAME =
      "(;FF[4]SZ[5]KM[0.5]HA[2]PB[Ann]PW[Bob]RE[B+3]AB[ba][db];W[cc]C[hello]LB[ae:x]"
          + ";AW[ee]C[set up](;B[ea])(;B[eb];W[]))";

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 4, 6})
  void transformationRetainsFirstMoveBranchesAndCurrentPosition(int transform) throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.leelaz = null;
      assertTrue(SGFParser.loadFromString("(;FF[4]SZ[5]KM[6.5];B[aa](;W[bb])(;W[cc]))"));
      env.board().nextMove(false);
      transform(env.board(), transform);
      assertEquals(1, env.board().getHistory().getMoveNumber());
      assertEquals(transform == 6 ? Stone.WHITE : Stone.BLACK, env.board().getData().lastMoveColor);
      assertEquals(2, env.board().getHistory().mainTrunkLength());
      assertEquals(2, env.current().numberOfChildren());
      awaitMoveListRefresh(env.board());
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 4, 6})
  void transformationRetainsLeadingPassColor(int transform) throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.leelaz = null;
      assertTrue(SGFParser.loadFromString("(;FF[4]SZ[5];W[];B[aa])"));
      transform(env.board(), transform);
      BoardData first = env.board().getHistory().getStart().next().orElseThrow().getData();
      assertTrue(first.isPassNode());
      assertEquals(transform == 6 ? Stone.BLACK : Stone.WHITE, first.lastMoveColor);
      assertEquals(2, env.board().getHistory().mainTrunkLength());
      awaitMoveListRefresh(env.board());
    }
  }

  @Test
  void turningKeepsSetUpStonesPlayersMarksAndTheSetUpInTheMiddle() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.leelaz = null;
      assertTrue(SGFParser.loadFromString(HANDICAP_GAME));
      Board board = env.board();
      board.goToMoveNumber(1);

      board.SpinAndMirror(1);

      BoardHistoryNode root = board.getHistory().getStart();
      assertStones(root, "..... ....X ..... ...X. .....");
      assertFalse(root.getData().blackToPlay, "white still plays first");
      BoardHistoryNode move = root.next().orElseThrow();
      assertEquals(move, board.getHistory().getCurrentHistoryNode());
      assertEquals("hello", move.getData().comment);
      assertEquals("aa:x", move.getData().getProperty("LB"));
      BoardHistoryNode setUp = move.next().orElseThrow();
      assertTrue(setUp.getData().isSnapshotNode());
      assertStones(setUp, "..... ....X ..O.. ...X. O....");
      assertStones(setUp.getVariation(0).orElseThrow(), "..... ....X ..O.. ...X. O...X");
      assertEquals(1, setUp.getVariation(1).orElseThrow().numberOfChildren());
      assertEquals("Ann", board.getHistory().getGameInfo().getPlayerBlack());
      assertEquals(2, board.getHistory().getGameInfo().getHandicap());
      String saved = SGFParser.saveToString(false);
      assertTrue(saved.contains("PB[Ann]") && saved.contains("HA[2]"), saved);

      assertTrue(board.cleanedit(), "a turn can be undone");
      assertStones(board.getHistory().getStart(), ".X... ...X. ..... ..... .....");
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void exchangingTheColoursGivesEachPlayerTheirOwnMoves() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.leelaz = null;
      assertTrue(SGFParser.loadFromString(HANDICAP_GAME));
      Board board = env.board();

      board.exchangeBlackWhite();

      BoardHistoryNode root = board.getHistory().getStart();
      assertStones(root, ".O... ...O. ..... ..... .....");
      assertTrue(root.getData().blackToPlay);
      assertEquals(Stone.BLACK, root.next().orElseThrow().getData().lastMoveColor);
      assertEquals("Bob", board.getHistory().getGameInfo().getPlayerBlack());
      assertEquals("Ann", board.getHistory().getGameInfo().getPlayerWhite());
      assertEquals("W+3", board.getHistory().getGameInfo().getResult());
      assertEquals(0, board.getHistory().getGameInfo().getHandicap());
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void theAnalysisTurnsWithThePosition() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.leelaz = null;
      assertTrue(SGFParser.loadFromString("(;SZ[5];B[aa];W[bb])"));
      Board board = env.board();
      board.goToMoveNumber(2);
      BoardData data = board.getData();
      MoveData move = new MoveData();
      move.coordinate = "B5";
      move.playouts = 300;
      move.winrate = 61;
      move.variation = new ArrayList<>(List.of("B5", "pass", "E1"));
      List<Double> ownership = new ArrayList<>(Collections.nCopies(25, 0.0));
      ownership.set(1, 0.9); // B5
      data.setPlayouts(300);
      data.winrate = 61;
      data.bestMoves = new ArrayList<>(List.of(move));
      data.estimateArray = ownership;

      board.SpinAndMirror(1);

      BoardData turned = board.getData();
      assertEquals(300, turned.getPlayouts());
      assertEquals(61, turned.winrate);
      assertEquals("E4", turned.bestMoves.get(0).coordinate);
      assertEquals(List.of("E4", "pass", "A1"), turned.bestMoves.get(0).variation);
      assertEquals(0.9, turned.estimateArray.get(5 + 4));
      assertEquals("B5", move.coordinate, "the old candidates are not touched");

      board.exchangeBlackWhite();
      assertEquals(0, board.getData().getPlayouts(), "the komi is the other player's now");
      awaitMoveListRefresh(board);
    }
  }

  private static void transform(Board board, int transform) {
    if (transform == 6) board.exchangeBlackWhite();
    else board.SpinAndMirror(transform);
  }

  private static void assertStones(BoardHistoryNode node, String rows) {
    BoardData data = node.getData();
    String[] shown = new String[Board.boardHeight];
    Zobrist zobrist = new Zobrist();
    for (int y = 0; y < Board.boardHeight; y++) {
      StringBuilder row = new StringBuilder();
      for (int x = 0; x < Board.boardWidth; x++) {
        Stone stone = data.stones[Board.getIndex(x, y)];
        row.append(stone.isBlack() ? 'X' : stone.isWhite() ? 'O' : '.');
        if (!stone.isEmpty()) zobrist.toggleStone(x, y, stone);
      }
      shown[y] = row.toString();
    }
    assertArrayEquals(rows.split(" "), shown);
    assertEquals(zobrist, data.zobrist, "ko checks compare this");
  }

  /** The move-list refresh runs on its own thread; let it finish before the harness closes. */
  private static void awaitMoveListRefresh(Board board) throws InterruptedException {
    CountDownLatch done = new CountDownLatch(1);
    board.setMovelistAll(done::countDown);
    assertTrue(done.await(10, TimeUnit.SECONDS), "move-list refresh should finish");
  }
}
