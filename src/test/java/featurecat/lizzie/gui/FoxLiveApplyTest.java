package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Live Fox moves join the main line without disturbing what the viewer did with the game. */
class FoxLiveApplyTest {
  private static final int SIZE = 19;
  private int savedWidth;
  private int savedHeight;

  private static final String TWO = "(;SZ[19]PB[a];B[dd];W[pp])";
  private static final String THREE = "(;SZ[19]PB[a];B[dd];W[pp];B[pd])";

  /** Live game positions by SGF text, standing in for the parser. */
  private final Map<String, int[][]> games = new HashMap<>();

  private String result = "";
  private BoardHistoryList board;
  private RecordingFrame frame;
  private FoxLiveApply apply;

  @BeforeEach
  void setUp() throws Exception {
    savedWidth = Board.boardWidth;
    savedHeight = Board.boardHeight;
    Board.boardWidth = SIZE;
    Board.boardHeight = SIZE;
    java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    frame =
        (RecordingFrame) ((sun.misc.Unsafe) field.get(null)).allocateInstance(RecordingFrame.class);
    frame.test = this;
    apply = new FoxLiveApply(frame, () -> board, sgf -> history(games.get(sgf)));
    games.put(TWO, new int[][] {{3, 3}, {15, 15}});
    games.put(THREE, new int[][] {{3, 3}, {15, 15}, {15, 3}});
  }

  @AfterEach
  void tearDown() {
    Board.boardWidth = savedWidth;
    Board.boardHeight = savedHeight;
  }

  @Test
  void newMovesKeepTheViewersVariationsAndAnalysis() {
    assertTrue(apply.apply(TWO, 2, SIZE));
    assertEquals(1, frame.loads);
    frame.followed = 0; // the load showed its last move
    BoardHistoryNode first = board.getStart().next().orElseThrow();
    BoardHistoryNode last = first.next().orElseThrow();
    last.getData().setPlayouts(500); // the engine analysed the latest move
    BoardHistoryNode tried = node(first, 9, 9, Stone.WHITE, 2);
    tried.reparentAsLastVariationOf(first); // and the viewer tried another reply
    board.setHead(tried);

    assertTrue(apply.apply(THREE, 3, SIZE));

    assertEquals(2, first.numberOfChildren(), "the tried variation stays");
    assertSame(last, first.next().orElseThrow(), "the live move stays the main line");
    assertEquals(500, last.getData().getPlayouts(), "analysis of existing moves stays");
    assertTrue(last.next().isPresent(), "the new live move is added");
    assertSame(tried, board.getCurrentHistoryNode(), "the viewer stays where they were");
    assertEquals(0, frame.followed, "not at the latest move: no jump");
    assertEquals(1, frame.loads, "merged, not reloaded");
  }

  @Test
  void followsWhenAtTheLatestMove() {
    apply.apply(TWO, 2, SIZE);
    frame.followed = 0;
    board.setHead(board.getStart().next().orElseThrow().next().orElseThrow());

    apply.apply(THREE, 3, SIZE);

    assertEquals(1, frame.followed);
  }

  @Test
  void anotherGameOnTheBoardIsLeftAlone() {
    apply.apply(TWO, 2, SIZE);
    BoardHistoryList opened = history(new int[][] {{16, 16}});
    board = opened; // the viewer opened a file

    assertTrue(apply.showsOtherGame());
    assertFalse(apply.apply(THREE, 3, SIZE));

    assertSame(opened, board);
    assertEquals(1, board.getStart().numberOfChildren());
    assertFalse(board.getStart().next().orElseThrow().next().isPresent(), "nothing merged in");
    assertEquals(1, frame.loads, "and nothing reloaded over it");
  }

  @Test
  void aTriedMoveAtTheEndBecomesAVariation() {
    apply.apply(TWO, 2, SIZE);
    BoardHistoryNode last = board.getStart().next().orElseThrow().next().orElseThrow();
    BoardHistoryNode tried = node(last, 9, 9, Stone.BLACK, 3);
    tried.reparentAsLastVariationOf(last); // played at the end: it is the main line for now

    apply.apply(THREE, 3, SIZE);

    assertEquals(2, last.numberOfChildren());
    assertEquals(15, last.next().orElseThrow().getData().lastMove.get()[0]);
    assertSame(tried, last.getVariations().get(1));
  }

  @Test
  void movesTakenBackLeaveAViewerWhoStudiesAlone() {
    apply.apply(THREE, 3, SIZE);
    BoardHistoryNode first = board.getStart().next().orElseThrow();
    BoardHistoryNode second = first.next().orElseThrow();
    BoardHistoryNode tried = node(first, 9, 9, Stone.WHITE, 2);
    tried.reparentAsLastVariationOf(first);
    board.setHead(tried);

    apply.apply(TWO, 2, SIZE);

    assertEquals(1, frame.loads, "the game is not loaded anew over the variation");
    assertSame(tried, board.getCurrentHistoryNode());

    String other = "(;SZ[19]PB[a];B[dd];W[pp];B[dp])";
    games.put(other, new int[][] {{3, 3}, {15, 15}, {3, 15}});
    apply.apply(other, 3, SIZE);

    assertEquals(3, second.next().orElseThrow().getData().lastMove.get()[0], "played instead");
    assertEquals(2, second.numberOfChildren(), "the move taken back is a variation now");
  }

  @Test
  void movesTakenBackDisappearForAViewerAtTheLatestMove() {
    apply.apply(THREE, 3, SIZE);
    board.setHead(board.getMainEnd());

    apply.apply(TWO, 2, SIZE);

    assertEquals(2, frame.loads);
    assertEquals(2, board.getMainEnd().getData().moveNumber);
  }

  @Test
  void aGameThatBeginsAfterTheRoomWasEnteredIsLoaded() {
    String empty = "(;SZ[19]KM[6.5])";
    String started = "(;SZ[19]KM[0]HA[2]PB[a]PW[b]AB[dp][pd])";
    games.put(empty, new int[0][]);
    games.put(started, new int[0][]);
    apply.apply(empty, 0, SIZE);

    apply.apply(started, 0, SIZE);

    assertEquals(2, frame.loads, "names, komi and handicap stones come with the start");
  }

  @Test
  void theResultIsShownWhenTheGameEnds() {
    apply.apply(TWO, 2, SIZE);
    String over = TWO.replace("PB[a]", "PB[a]RE[W+]");
    games.put(over, games.get(TWO));
    result = "W+";

    apply.apply(over, 2, SIZE);

    assertEquals("W+", board.getGameInfo().getResult());
    assertEquals("W+", frame.result);
    assertEquals(1, frame.loads);
  }

  private BoardHistoryList history(int[][] moves) {
    BoardHistoryList h = new BoardHistoryList(BoardData.empty(SIZE, SIZE));
    h.getGameInfo().setResultNoUI(result);
    BoardHistoryNode node = h.getStart();
    for (int i = 0; i < moves.length; i++) {
      BoardHistoryNode next =
          node(node, moves[i][0], moves[i][1], i % 2 == 0 ? Stone.BLACK : Stone.WHITE, i + 1);
      next.reparentAsLastVariationOf(node);
      node = next;
    }
    return h;
  }

  private static BoardHistoryNode node(
      BoardHistoryNode parent, int x, int y, Stone color, int moveNumber) {
    Stone[] stones = parent.getData().stones.clone();
    stones[Board.getIndex(x, y)] = color;
    return new BoardHistoryNode(
        BoardData.move(
            stones,
            new int[] {x, y},
            color,
            color == Stone.WHITE,
            new Zobrist(),
            moveNumber,
            new int[SIZE * SIZE],
            0,
            0,
            50,
            0));
  }

  private static class RecordingFrame extends LizzieFrame {
    FoxLiveApplyTest test;
    int loads;
    int followed;
    String result;

    @Override
    public void setResult(String result) {
      this.result = result;
    }

    @Override
    public boolean loadSgfString(
        String sgf, int delay, boolean readKomi, boolean reset, Runnable afterLoad) {
      loads++;
      test.board = test.history(test.games.get(sgf));
      afterLoad.run();
      return true;
    }

    @Override
    public void lastMove() {
      followed++;
    }

    @Override
    public void refresh() {}
  }
}
