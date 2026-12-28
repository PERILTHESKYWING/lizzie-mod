package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.NodeInfo;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.table.AbstractTableModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MoveListRowsTest {
  private static final int BEST_SCORE =
      MoveListRows.DETAILS.indexOf(MoveListRows.Column.BEST_SCORE);
  private static final int SCORE = MoveListRows.DETAILS.indexOf(MoveListRows.Column.SCORE);

  private Board board;
  private Config config;

  @BeforeEach
  void keepTheApp() {
    board = Lizzie.board;
    config = Lizzie.config;
  }

  @AfterEach
  void giveItBack() {
    Lizzie.board = board;
    Lizzie.config = config;
  }

  @Test
  void scoresAreInTheOrderTheyRead() {
    // Shown: the score after the move is 4, -2 and 10; the best move's was 5, 7 and 10.
    List<NodeInfo> moves = List.of(scored(1, -4, -1), scored(2, 2, -9), scored(3, -10, 0));
    assertEquals(List.of(3, 1, 2), sorted(moves, SCORE, false));
    assertEquals(List.of(2, 1, 3), sorted(moves, SCORE, true));
    assertEquals(List.of(3, 2, 1), sorted(moves, BEST_SCORE, false));
    assertEquals(List.of(1, 2, 3), sorted(moves, BEST_SCORE, true));
  }

  @Test
  void everyColumnCanBeTurnedAround() {
    List<NodeInfo> moves = List.of(scored(4, -4, -1), scored(1, 2, -9), scored(3, -10, 2));
    int loss = MoveListRows.PLAYER.indexOf(MoveListRows.Column.SCORE_LOSS);
    assertEquals(List.of(1, 3, 4), sorted(moves, 1, false));
    assertEquals(List.of(4, 3, 1), sorted(moves, 1, true));
    assertEquals(List.of(1, 3, 4), order(moves, MoveListRows.PLAYER, loss, false, true), "size");
    assertEquals(List.of(3, 4, 1), order(moves, MoveListRows.PLAYER, loss, false, false), "gain");
    assertEquals(List.of(4, 1, 3), sorted(moves, -1, false), "no column");
  }

  @Test
  void theSecondEnginesWindowListsItsOwnLossesForBothPlayers() throws Exception {
    BoardHistoryList history = threeMoves();
    BoardHistoryNode start = history.getStart();
    BoardHistoryNode afterBlack = start.next().get();
    start.nodeInfoMain2 = info(1, true, -7);
    afterBlack.nodeInfoMain = info(2, false, -20);
    afterBlack.nodeInfoMain2 = info(2, false, -3);
    MoveListFrame frame = secondEngineFrame(history);

    AbstractTableModel black = frame.getTableModelMin1();
    AbstractTableModel white = frame.getTableModelMin2();

    assertEquals(1, black.getRowCount());
    assertEquals("-7.00↓", black.getValueAt(0, 2));
    assertEquals(1, white.getRowCount());
    assertEquals("-3.00↓", white.getValueAt(0, 2));
  }

  @Test
  void theRowOnTopIsCountedForTheEngineThatFillsIt() throws Exception {
    BoardHistoryList history = threeMoves();
    BoardHistoryNode beforeCurrent = history.getCurrentHistoryNode().previous().get();
    beforeCurrent.nodeInfo = info(3, true, -5);
    MoveListFrame frame = secondEngineFrame(history);
    Lizzie.config.moveListTopCurNode = true;

    AbstractTableModel all = frame.getTableModel();
    assertEquals(0, all.getRowCount(), "only the first engine has looked at this move");
    beforeCurrent.nodeInfoMain2 = info(3, true, -4);
    assertEquals(2, all.getRowCount(), "on top and in its place");
    assertEquals("-4.00↓", all.getValueAt(0, 3));
  }

  @Test
  void theMouseFindsMovesOnTheLineItIsGiven() {
    BoardHistoryList history = threeMoves();
    BoardHistoryNode start = history.getStart();
    BoardHistoryNode end = history.getCurrentHistoryNode();
    assertSame(end, MoveListRows.at(start, 3));
    assertSame(start.next().get(), MoveListRows.at(end, 1));
    assertSame(end, MoveListRows.at(start, 40), "right of the game's last move");
  }

  @Test
  void aLargeAverageScoreLossFillsItsBar() throws Exception {
    LizzieFrame mainWindow = Lizzie.frame;
    Font font = LizzieFrame.uiFont;
    ResourceBundle texts = Lizzie.resourceBundle;
    try {
      BoardHistoryList history = threeMoves();
      history.getStart().nodeInfoMain = scored(1, 0, -12);
      MoveListFrame window = secondEngineFrame(history);
      window.isMainEngine = true;
      Lizzie.config.matchAiFirstMove = -1;
      Lizzie.config.matchAiLastMove = 1000;
      Lizzie.frame = allocate(LizzieFrame.class);
      LizzieFrame.uiFont = new Font(Font.DIALOG, Font.PLAIN, 12);
      Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);
      set(window, "keyPanel_tooltip1", new JPanel());
      set(window, "keyPanel_tooltip2", new JPanel());
      BufferedImage panel = new BufferedImage(500, 400, BufferedImage.TYPE_INT_RGB);

      Graphics2D g = panel.createGraphics();
      window.drawKeyPanel(g, 500, 400);
      g.dispose();

      int black = 0;
      for (int x = 13; x < 200; x++) if (panel.getRGB(x, 275) == Color.BLACK.getRGB()) black++;
      assertTrue(black > 100, "12 points a move are the longest bar, not none: " + black);
    } finally {
      Lizzie.frame = mainWindow;
      LizzieFrame.uiFont = font;
      Lizzie.resourceBundle = texts;
    }
  }

  @Test
  void theLossChartNamesItsMoves() {
    assertEquals(0, MoveListFrame.movesBefore(-1), "the whole game: 10, 20, 30, not 010, 020");
    assertEquals(0, MoveListFrame.movesBefore(1));
    assertEquals(29, MoveListFrame.movesBefore(30), "10 moves from move 30 on end with 39");
  }

  private static List<Integer> sorted(List<NodeInfo> moves, int column, boolean turned) {
    return order(moves, MoveListRows.DETAILS, column, turned, true);
  }

  private static List<Integer> order(
      List<NodeInfo> moves,
      List<MoveListRows.Column> columns,
      int column,
      boolean turned,
      boolean bySize) {
    List<NodeInfo> rows = new ArrayList<>(moves);
    rows.sort(MoveListRows.order(columns, column, turned, bySize));
    return rows.stream().map(info -> info.moveNum).toList();
  }

  private static NodeInfo scored(int moveNumber, double scoreLead, double scoreMeanDiff) {
    NodeInfo info = info(moveNumber, true, -1);
    info.scoreLead = scoreLead;
    info.scoreMeanDiff = scoreMeanDiff;
    return info;
  }

  private static NodeInfo info(int moveNumber, boolean black, double diffWinrate) {
    NodeInfo info = new NodeInfo();
    info.analyzed = true;
    info.moveNum = moveNumber;
    info.isBlack = black;
    info.diffWinrate = diffWinrate;
    info.coords = new int[] {moveNumber, 0};
    return info;
  }

  private static BoardHistoryList threeMoves() {
    BoardHistoryList history = new BoardHistoryList(BoardData.empty(19, 19));
    for (int number = 1; number <= 3; number++) {
      Stone[] stones = history.getStones().clone();
      Stone color = number % 2 == 1 ? Stone.BLACK : Stone.WHITE;
      stones[Board.getIndex(number, 0)] = color;
      history.add(
          BoardData.move(
              stones,
              new int[] {number, 0},
              color,
              color == Stone.WHITE,
              new Zobrist(),
              number,
              new int[stones.length],
              0,
              0,
              50,
              0));
    }
    return history;
  }

  private static MoveListFrame secondEngineFrame(BoardHistoryList history) throws Exception {
    Lizzie.config = allocate(Config.class);
    Board board = allocate(Board.class);
    board.setHistory(history);
    Lizzie.board = board;
    MoveListFrame frame = allocate(MoveListFrame.class);
    frame.showBranch = new JComboBox<>(new String[] {"Main", "Current"});
    set(frame, "checkBlack", new JCheckBox("", true));
    set(frame, "checkWhite", new JCheckBox("", true));
    return frame;
  }

  private static void set(MoveListFrame frame, String name, Object value) throws Exception {
    Field field = MoveListFrame.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(frame, value);
  }

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return (T) ((sun.misc.Unsafe) field.get(null)).allocateInstance(type);
  }
}
