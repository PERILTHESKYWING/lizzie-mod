package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** A game of the Yike Live Center on the board, as its moves arrive. */
class YikeLiveGameOnBoardTest {
  private static final String THREE = ";B[pd];W[dp];B[pq]";

  private final ResourceBundle previousBundle = Lizzie.resourceBundle;
  private final Config previousConfig = Lizzie.config;
  private final LizzieFrame previousFrame = Lizzie.frame;
  private final Board previousBoard = Lizzie.board;
  private final Leelaz previousEngine = Lizzie.leelaz;
  private final int previousWidth = Board.boardWidth;
  private final int previousHeight = Board.boardHeight;

  private OnlineDialog dialog;
  private Frame frame;

  @BeforeEach
  void setUp() throws Exception {
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);
    Lizzie.config = allocate(Config.class);
    Lizzie.config.readKomi = true;
    Lizzie.leelaz = null;
    Lizzie.frame = frame = allocate(Frame.class);
    Lizzie.board = allocate(Board.class);
    Board.boardWidth = Board.boardHeight = 19;
    Lizzie.board.setHistory(new BoardHistoryList(BoardData.empty(19, 19)));
    dialog = allocate(OnlineDialog.class);
    set("resourceBundle", Lizzie.resourceBundle);
    set("txtUrl", new JTextField("https://home.yikeweiqi.com/#/live/new-room/201131/0/0"));
    set("type", YikeUrlInfo.TYPE_NEW_LIVE_ROOM);
    set("firstTime", true);
    set("activeYikeSession", OnlineDialog.YikeSessionState.empty());
    set("pendingYikeSession", OnlineDialog.YikeSessionState.empty());
  }

  @AfterEach
  void restore() {
    Lizzie.resourceBundle = previousBundle;
    Lizzie.config = previousConfig;
    Lizzie.frame = previousFrame;
    Lizzie.board = previousBoard;
    Lizzie.leelaz = previousEngine;
    Board.boardWidth = previousWidth;
    Board.boardHeight = previousHeight;
  }

  @Test
  void aViewerWhoWentBackStaysThere() throws Exception {
    arrives(THREE, 2, "");
    BoardHistoryNode first = history().getStart().next().orElseThrow();
    history().setHead(first);
    BoardHistoryNode tried = tryMove(first, 9, 9, Stone.WHITE, 2, false);
    history().setHead(tried);

    arrives(THREE + ";W[dd]", 2, "");

    assertSame(tried, history().getCurrentHistoryNode(), "not pulled to the last move");
    assertEquals(2, first.numberOfChildren(), "and the tried move is still there");
    assertEquals(4, history().getMainEnd().getData().moveNumber, "the new move joined the game");
  }

  @Test
  void aMoveTriedAtTheEndDoesNotBecomePartOfTheGame() throws Exception {
    arrives(THREE, 2, "");
    BoardHistoryNode last = history().getCurrentHistoryNode();
    // As Board.place does while a game is followed online: a placeholder keeps the main line free.
    BoardHistoryNode placeholder = tryMove(last, -1, -1, Stone.WHITE, 4, true);
    BoardHistoryNode tried = tryMove(last, 9, 9, Stone.WHITE, 4, false);
    history().setHead(tried);

    arrives(THREE + ";W[dd];B[cf]", 2, "");

    BoardHistoryNode next = last.next().orElseThrow();
    assertEquals(3, next.getData().lastMove.orElseThrow()[0], "the move really played");
    assertTrue(next.next().isPresent());
    assertFalse(last.getVariations().contains(placeholder));
    assertTrue(last.getVariations().contains(tried));
    assertSame(tried, history().getCurrentHistoryNode());
  }

  @Test
  void aViewerAtTheLatestMoveFollowsAndKeepsWhatWasTried() throws Exception {
    arrives(THREE, 2, "");
    BoardHistoryNode first = history().getStart().next().orElseThrow();
    tryMove(first, 9, 9, Stone.WHITE, 2, false);

    arrives(THREE + ";W[dd]", 2, "");

    assertEquals(4, history().getCurrentHistoryNode().getData().moveNumber);
    assertEquals(2, history().getStart().next().orElseThrow().numberOfChildren());
  }

  @Test
  void theResultIsShownWhenTheGameEnds() throws Exception {
    arrives(THREE, 2, "");
    history().setHead(history().getStart());

    arrives(THREE, 3, "黑中盘胜");

    assertEquals("黑中盘胜", frame.result);
    assertTrue(history().getMainEnd().getData().comment.startsWith("黑中盘胜"));
    assertEquals("黑中盘胜", history().getGameInfo().getResult());
  }

  /**
   * The end by resignation brings no move, so what was tried after the last one is not the game.
   */
  @Test
  void aMoveTriedAfterTheLastOneIsNoPartOfAGameThatEnds() throws Exception {
    arrives(THREE, 2, "");
    BoardHistoryNode last = history().getCurrentHistoryNode();
    tryMove(last, -1, -1, Stone.WHITE, 4, true);
    tryMove(last, 9, 9, Stone.WHITE, 4, false);
    history().setHead(last);

    arrives(THREE, 3, "黑中盘胜");

    assertEquals(3, history().getMainEnd().getData().moveNumber);
    assertTrue(history().getMainEnd().getData().comment.startsWith("黑中盘胜"));
    assertEquals(2, history().getMainEnd().numberOfChildren(), "what was tried is still there");
  }

  private static BoardHistoryList history() {
    return Lizzie.board.getHistory();
  }

  private void arrives(String moves, int status, String result) throws Exception {
    JSONObject game =
        new JSONObject()
            .put("sgf", "(;GM[1]FF[4]CA[UTF-8]SZ[19]RU[jp]KM[6.5]HA[0]PB[一]PW[二]" + moves + ")")
            .put("status", status)
            .put("handicap", "0")
            .put("game_result", result);
    String answer = new JSONObject().put("status", 0).put("result", game).toString();
    SwingUtilities.invokeAndWait(() -> dialog.parseSgf(answer, "", 0, false, false));
  }

  private static BoardHistoryNode tryMove(
      BoardHistoryNode parent, int x, int y, Stone color, int number, boolean placeholder) {
    Stone[] stones = parent.getData().stones.clone();
    BoardData data;
    if (placeholder) {
      data = parent.getData().clone();
      data =
          BoardData.pass(
              stones,
              color,
              color == Stone.WHITE,
              data.zobrist,
              number,
              data.moveNumberList,
              0,
              0,
              50,
              0);
      data.dummy = true;
    } else {
      stones[Board.getIndex(x, y)] = color;
      data =
          BoardData.move(
              stones,
              new int[] {x, y},
              color,
              color == Stone.WHITE,
              parent.getData().zobrist,
              number,
              new int[19 * 19],
              0,
              0,
              50,
              0);
    }
    BoardHistoryNode node = new BoardHistoryNode(data);
    node.reparentAsLastVariationOf(parent);
    return node;
  }

  private void set(String name, Object value) throws Exception {
    Field field = OnlineDialog.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(dialog, value);
  }

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    return (T) ((Unsafe) unsafe.get(null)).allocateInstance(type);
  }

  private static class Frame extends LizzieFrame {
    String result;

    @Override
    public void refresh() {}

    @Override
    public void setPlayers(String white, String black) {}

    @Override
    public void setResult(String result) {
      this.result = result;
    }

    @Override
    public void scheduleYikeLiveCurveCompletion(String sourceUrl) {}

    @Override
    public void updateYikeLiveSyncStatus(String url, String status) {
      throw new AssertionError(status);
    }
  }
}
