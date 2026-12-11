package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.analysis.ReanalysisPlan;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Re-analyse asks when every move is already analysed instead of doing nothing. */
class ReanalyzeGameButtonTest {
  private static final int BOARD_SIZE = 3;
  private static final int BOARD_AREA = BOARD_SIZE * BOARD_SIZE;

  private Config previousConfig;
  private ResourceBundle previousBundle;
  private LizzieFrame previousFrame;
  private final AtomicInteger started = new AtomicInteger();
  private final List<String> asked = new ArrayList<>();

  @BeforeEach
  void setUp() throws Exception {
    previousConfig = Lizzie.config;
    previousBundle = Lizzie.resourceBundle;
    previousFrame = Lizzie.frame;
    Config config = allocate(Config.class);
    config.analysisMaxVisits = 300;
    Lizzie.config = config;
    Lizzie.frame = null;
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.ROOT);
  }

  @AfterEach
  void tearDown() {
    Lizzie.config = previousConfig;
    Lizzie.resourceBundle = previousBundle;
    Lizzie.frame = previousFrame;
  }

  @Test
  void aFullyAnalysedGameAsksInsteadOfSendingAnEmptyRequest() {
    List<BoardHistoryNode> game = game(4);
    for (BoardHistoryNode node : game.subList(1, game.size())) analyse(node, 500);

    ReanalyzeGameButton.run(game.get(0), started::incrementAndGet, ask(false));

    assertEquals(0, started.get());
    assertEquals(1, asked.size());
    assertTrue(asked.get(0).contains("Analyse the whole game again anyway?"), asked.get(0));
    assertFalse(game.get(2).getData().isChanged, "no: nothing changes");
  }

  @Test
  void analysingAgainAnywayRedoesEveryAnalysedMove() {
    List<BoardHistoryNode> game = game(4);
    for (BoardHistoryNode node : game) analyse(node, 500);

    ReanalyzeGameButton.run(game.get(0), started::incrementAndGet, ask(true));

    assertEquals(1, started.get());
    for (BoardHistoryNode node : game.subList(1, game.size())) {
      assertTrue(node.getData().isChanged, "every move is sent again");
    }
    assertEquals(4, ReanalysisPlan.movesToRedo(game.get(0)));
    assertFalse(game.get(0).getData().isChanged, "the root is never sent: it would stay stale");
  }

  @Test
  void staleOrShallowMovesStartTheAnalysisWithoutAsking() {
    List<BoardHistoryNode> game = game(4);
    for (BoardHistoryNode node : game.subList(1, game.size())) analyse(node, 500);
    game.get(3).getData().isChanged = true;

    ReanalyzeGameButton.run(game.get(0), started::incrementAndGet, ask(false));
    game.get(3).getData().isChanged = false;
    analyse(game.get(2), 120);
    ReanalyzeGameButton.run(game.get(0), started::incrementAndGet, ask(false));

    assertEquals(2, started.get());
    assertEquals(List.of(), asked);
  }

  @Test
  void anEmptyBoardOrNoGameIsLeftToTheAnalysisItself() {
    ReanalyzeGameButton.run(game(0).get(0), started::incrementAndGet, ask(false));
    ReanalyzeGameButton.run(null, started::incrementAndGet, ask(false));

    assertEquals(2, started.get());
    assertEquals(List.of(), asked);
  }

  private Predicate<String> ask(boolean answer) {
    return question -> {
      asked.add(question);
      return answer;
    };
  }

  private static List<BoardHistoryNode> game(int moves) {
    List<BoardHistoryNode> nodes = new ArrayList<>();
    BoardHistoryNode node = new BoardHistoryNode(BoardData.empty(BOARD_SIZE, BOARD_SIZE));
    nodes.add(node);
    for (int i = 1; i <= moves; i++) {
      node = node.add(new BoardHistoryNode(moveData(i % 2 == 1 ? Stone.BLACK : Stone.WHITE, i)));
      nodes.add(node);
    }
    return nodes;
  }

  private static void analyse(BoardHistoryNode node, int visits) {
    MoveData move = new MoveData();
    move.coordinate = "B2";
    move.playouts = visits;
    move.winrate = 50.0;
    move.variation = List.of("B2");
    BoardData data = node.getData();
    data.setPlayouts(visits);
    data.winrate = 50.0;
    data.bestMoves = List.of(move);
  }

  private static BoardData moveData(Stone color, int moveNumber) {
    Stone[] stones = new Stone[BOARD_AREA];
    Arrays.fill(stones, Stone.EMPTY);
    stones[moveNumber % BOARD_AREA] = color;
    return BoardData.move(
        stones,
        new int[] {moveNumber % BOARD_SIZE, (moveNumber / BOARD_SIZE) % BOARD_SIZE},
        color,
        color == Stone.WHITE,
        new Zobrist(),
        moveNumber,
        new int[BOARD_AREA],
        0,
        0,
        50.0,
        0);
  }

  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
  }
}
