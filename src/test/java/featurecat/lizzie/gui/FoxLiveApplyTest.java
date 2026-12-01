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

  /** Live game positions by SGF text, standing in for the parser. */
  private final Map<String, int[][]> games = new HashMap<>();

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
    games.put("two", new int[][] {{3, 3}, {15, 15}});
    games.put("three", new int[][] {{3, 3}, {15, 15}, {15, 3}});
  }

  @AfterEach
  void tearDown() {
    Board.boardWidth = savedWidth;
    Board.boardHeight = savedHeight;
  }

  @Test
  void newMovesKeepTheViewersVariationsAndAnalysis() {
    assertTrue(apply.apply("two", 2, SIZE));
    assertEquals(1, frame.loads);
    frame.followed = 0; // the load showed its last move
    BoardHistoryNode first = board.getStart().next().orElseThrow();
    BoardHistoryNode last = first.next().orElseThrow();
    last.getData().setPlayouts(500); // the engine analysed the latest move
    BoardHistoryNode tried = node(first, 9, 9, Stone.WHITE, 2);
    tried.reparentAsLastVariationOf(first); // and the viewer tried another reply
    board.setHead(tried);

    assertTrue(apply.apply("three", 3, SIZE));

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
    apply.apply("two", 2, SIZE);
    frame.followed = 0;
    board.setHead(board.getStart().next().orElseThrow().next().orElseThrow());

    apply.apply("three", 3, SIZE);

    assertEquals(1, frame.followed);
  }

  @Test
  void anotherGameOnTheBoardIsLeftAlone() {
    apply.apply("two", 2, SIZE);
    BoardHistoryList opened = history(new int[][] {{16, 16}});
    board = opened; // the viewer opened a file

    assertFalse(apply.apply("three", 3, SIZE));

    assertSame(opened, board);
    assertEquals(1, board.getStart().numberOfChildren());
    assertFalse(board.getStart().next().orElseThrow().next().isPresent(), "nothing merged in");
    assertEquals(1, frame.loads, "and nothing reloaded over it");
  }

  @Test
  void aTriedMoveAtTheEndBecomesAVariation() {
    apply.apply("two", 2, SIZE);
    BoardHistoryNode last = board.getStart().next().orElseThrow().next().orElseThrow();
    BoardHistoryNode tried = node(last, 9, 9, Stone.BLACK, 3);
    tried.reparentAsLastVariationOf(last); // played at the end: it is the main line for now

    apply.apply("three", 3, SIZE);

    assertEquals(2, last.numberOfChildren());
    assertEquals(15, last.next().orElseThrow().getData().lastMove.get()[0]);
    assertSame(tried, last.getVariations().get(1));
  }

  private BoardHistoryList history(int[][] moves) {
    BoardHistoryList h = new BoardHistoryList(BoardData.empty(SIZE, SIZE));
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
