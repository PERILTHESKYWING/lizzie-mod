package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.MoveData;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Deleting, recolouring, moving and inserting stones in a game changes only what it has to. */
class StoneEditTest {
  private static final String HANDICAP =
      "(;SZ[9]HA[2]AB[cc][gg];W[cg]C[hello];B[gc]TR[gc](;W[ee];B[ef])(;W[df];B[de]))";

  @Test
  void deletingAMoveKeepsTheOtherVariationsAndThePlaceInTheGame() throws Exception {
    try (RulesLayerTestHarness env = open(HANDICAP)) {
      Board board = env.board();
      board.goToMoveNumber(3); // W E5

      board.editMove(at("C3"), false, true);

      assertGame("[C7 G3]w B:G7{hello} (W:E5 B:E4)(W:D4 B:D5)".replace("{hello}", ""), board);
      assertEquals("W:E5", name(board.getHistory().getCurrentHistoryNode()));
      assertEquals("gc", node(board, 1).getData().getProperty("TR"), "marks stay");
      assertTrue(board.cleanedit());
      assertGame("[C7 G3]w W:C3 B:G7 (W:E5 B:E4)(W:D4 B:D5)", board);
      await(board);
    }
  }

  @Test
  void deletingAHandicapStoneKeepsTheOtherOnesAndTheVariations() throws Exception {
    try (RulesLayerTestHarness env = open(HANDICAP)) {
      Board board = env.board();
      board.moveToAnyPosition(node(board, 2).getVariation(1).orElseThrow()); // W D4

      board.editMove(at("C7"), false, true);

      assertGame("[G3]w W:C3 B:G7 (W:E5 B:E4)(W:D4 B:D5)", board);
      assertEquals("W:D4", name(board.getHistory().getCurrentHistoryNode()));
      assertEquals("hello", node(board, 1).getData().comment);
      assertTrue(board.getData().stones[Board.getIndex(2, 2)].isEmpty());
      await(board);
    }
  }

  @Test
  void aHandicapStoneCanBeRecolouredAndMoved() throws Exception {
    try (RulesLayerTestHarness env = open(HANDICAP)) {
      Board board = env.board();
      board.goToMoveNumber(2);
      board.editMove(at("C7"), true, false);
      assertGame("[c7 G3]w W:C3 B:G7 (W:E5 B:E4)(W:D4 B:D5)", board);
      board.moveStone(at("G3"), at("H2"));
      assertGame("[c7 H2]w W:C3 B:G7 (W:E5 B:E4)(W:D4 B:D5)", board);
      assertEquals("B:G7", name(board.getHistory().getCurrentHistoryNode()));
      assertTrue(SGFParser.saveToString(false).contains("AW[cc]"));
      await(board);
    }
  }

  @Test
  void capturesAreWorkedOutAgain() throws Exception {
    // White takes the corner stone; with the taking stone elsewhere Black lives there.
    try (RulesLayerTestHarness env = open("(;SZ[9];B[aa];W[ab];B[ee];W[ba];B[ff])")) {
      Board board = env.board();
      board.goToMoveNumber(5);
      assertEquals(1, board.getData().whiteCaptures);

      board.moveStone(at("B9"), at("J1"));

      assertGame("[]b B:A9 W:A8 B:E5 W:J1 B:F4", board);
      assertEquals(0, board.getData().whiteCaptures);
      assertTrue(board.getData().stones[Board.getIndex(0, 0)].isBlack());
      await(board);
    }
  }

  @Test
  void aMoveThatIsNotPossibleAnyMoreIsLeftOutAndTheRestStays() throws Exception {
    try (RulesLayerTestHarness env = open("(;SZ[9];B[cc];W[gg];B[dd];W[ee])")) {
      Board board = env.board();
      board.goToMoveNumber(2);

      board.moveStone(at("C7"), at("D6")); // where Black plays at move 3

      assertGame("[]b B:D6 W:G3 W:E5", board);
      await(board);
    }
  }

  @Test
  void aChangeThatWouldTakeTheStoneOffTheBoardIsRefused() throws Exception {
    // Black at A9 between two white stones has no liberty.
    try (RulesLayerTestHarness env = open("(;SZ[9];W[ab];W[ba];W[aa];B[ee])")) {
      Board board = env.board();
      board.goToMoveNumber(4);

      board.editMove(at("A9"), true, false);

      assertGame("[]w W:A8 W:B9 W:A9 B:E5", board);
      assertFalse(board.canUndoEdit(), "nothing happened, so there is nothing to undo");
      board.moveStone(at("A9"), at("E5"));
      assertGame("[]w W:A8 W:B9 W:A9 B:E5", board);
      await(board);
    }
  }

  @Test
  void analysisStaysAndIsStaleWhereThePositionChanged() throws Exception {
    try (RulesLayerTestHarness env = open("(;SZ[9];B[cc];W[gg];B[dd];W[ee])")) {
      Board board = env.board();
      for (int move = 0; move <= 4; move++) analyse(node(board, move), "G7");
      board.goToMoveNumber(4);

      board.moveStone(at("G3"), at("G4"));

      assertFalse(node(board, 1).getData().isChanged);
      assertEquals(500, node(board, 1).getData().getPlayouts());
      for (int move = 2; move <= 4; move++) {
        assertEquals(500, node(board, move).getData().getPlayouts());
        assertTrue(node(board, move).getData().isChanged);
      }

      board.editMove(at("G4"), false, true); // now Black plays twice in a row

      assertEquals(0, node(board, 1).getData().getPlayouts(), "those were White's candidates");
      assertTrue(node(board, 1).getData().blackToPlay);
      assertEquals(500, node(board, 2).getData().getPlayouts());
      await(board);
    }
  }

  @Test
  void insertingKeepsTheSetUpInTheMiddleOfTheGame() throws Exception {
    try (RulesLayerTestHarness env =
        open("(;SZ[9];B[cc]LB[cc:A];W[gg]LB[gg:B];AW[aa]AE[cc]C[set up];B[dd]MA[dd];W[ee])")) {
      Board board = env.board();
      board.goToMoveNumber(1);

      board.insertMove(at("H8"), false);

      assertGame("[]b B:C7 W:H8 W:G3 [a9 -C7]b B:D6 W:E5", board);
      assertEquals("W:H8", name(board.getHistory().getCurrentHistoryNode()));
      assertEquals("gg:B", node(board, 3).getData().getProperty("LB"));
      assertEquals("set up", node(board, 4).getData().comment);
      assertTrue(node(board, 6).getData().stones[Board.getIndex(0, 0)].isWhite());
      assertTrue(node(board, 6).getData().stones[Board.getIndex(2, 2)].isEmpty());
      String saved = SGFParser.saveToString(false);
      assertTrue(saved.contains("AW[aa]") && saved.contains("AE[cc]"), saved);
      await(board);
    }
  }

  private static RulesLayerTestHarness open(String sgf) throws Exception {
    RulesLayerTestHarness env = RulesLayerTestHarness.open(9);
    Lizzie.leelaz = null;
    assertTrue(SGFParser.loadFromString(sgf));
    return env;
  }

  private static int[] at(String name) {
    return Board.convertNameToCoordinates(name);
  }

  private static BoardHistoryNode node(Board board, int depth) {
    return board.getHistory().getStart().childAtDepth(depth);
  }

  private static void analyse(BoardHistoryNode node, String candidate) {
    MoveData move = new MoveData();
    move.coordinate = candidate;
    move.playouts = 500;
    move.variation = new ArrayList<>(List.of(candidate));
    node.getData().setPlayouts(500);
    node.getData().winrate = 50;
    node.getData().bestMoves = new ArrayList<>(List.of(move));
  }

  /** "[set-up stones, white in small letters]side to play, then the moves (with)(variations)". */
  private static void assertGame(String expected, Board board) {
    StringBuilder game = new StringBuilder();
    describe(board.getHistory().getStart(), game);
    assertEquals(expected, game.toString());
    check(board.getHistory().getStart());
  }

  private static void describe(BoardHistoryNode node, StringBuilder text) {
    text.append(name(node));
    for (BoardHistoryNode child : node.getVariations()) {
      boolean fork = node.numberOfChildren() > 1;
      if (!fork || child == node.getVariations().get(0)) text.append(' ');
      if (fork) text.append('(');
      describe(child, text);
      if (fork) text.append(')');
    }
  }

  private static String name(BoardHistoryNode node) {
    BoardData data = node.getData();
    if (data.isMoveNode()) {
      int[] move = data.lastMove.orElseThrow();
      return (data.lastMoveColor.isBlack() ? "B:" : "W:")
          + Board.convertCoordinatesToName(move[0], move[1]);
    }
    List<String> stones = new ArrayList<>();
    Stone[] before = node.previous().map(n -> n.getData().stones).orElse(null);
    for (int index = 0; index < data.stones.length; index++) {
      Stone old = before == null ? Stone.EMPTY : before[index];
      if (data.stones[index] == old) continue;
      int[] point = Board.getCoord(index);
      String name = Board.convertCoordinatesToName(point[0], point[1]);
      if (data.stones[index].isEmpty()) name = "-" + name;
      stones.add(data.stones[index].isWhite() ? name.toLowerCase() : name);
    }
    return "[" + String.join(" ", stones) + "]" + (data.blackToPlay ? "b" : "w");
  }

  /** Every node hangs on its parent and its hash fits its stones. */
  private static void check(BoardHistoryNode node) {
    Zobrist zobrist = new Zobrist();
    for (int index = 0; index < node.getData().stones.length; index++) {
      int[] point = Board.getCoord(index);
      zobrist.toggleStone(point[0], point[1], node.getData().stones[index]);
    }
    assertEquals(zobrist, node.getData().zobrist);
    for (BoardHistoryNode child : node.getVariations()) {
      assertEquals(node, child.previous().orElseThrow());
      check(child);
    }
  }

  /** The move-list refresh runs on its own thread; let it finish before the harness closes. */
  private static void await(Board board) throws InterruptedException {
    CountDownLatch done = new CountDownLatch(1);
    board.setMovelistAll(done::countDown);
    assertTrue(done.await(10, TimeUnit.SECONDS), "move-list refresh should finish");
  }
}
