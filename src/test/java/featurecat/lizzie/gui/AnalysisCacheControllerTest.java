package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.AnalysisDiskCache;
import featurecat.lizzie.rules.AnalysisPayloads;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnalysisCacheControllerTest {
  private static final int[][] MOVES = {{3, 3}, {15, 15}, {15, 3}, {3, 15}, {9, 9}};
  @TempDir Path dir;
  private Config previousConfig;

  @BeforeEach
  void config() throws Exception {
    // Parsing analysis text reads the suggestion limit from the settings.
    previousConfig = Lizzie.config;
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    Lizzie.config = (Config) ((sun.misc.Unsafe) field.get(null)).allocateInstance(Config.class);
  }

  @AfterEach
  void restoreConfig() {
    Lizzie.config = previousConfig;
  }

  private final Deque<Runnable> retries = new ArrayDeque<>();
  private int lateFills;

  private static final String ENGINE = "KataGo";

  private static AnalysisDiskCache.Scope scope(BoardHistoryList history) {
    return new AnalysisDiskCache.Scope(
        AnalysisDiskCache.namespace(history.getGameInfo().getKomi(), "rules", "b18-network"),
        ENGINE);
  }

  private AnalysisCacheController controller() {
    return controllerWith(AnalysisCacheControllerTest::scope);
  }

  private AnalysisCacheController controllerWith(
      Function<BoardHistoryList, AnalysisDiskCache.Scope> scopeOf) {
    return new AnalysisCacheController(
        new AnalysisDiskCache(dir.resolve("positions.bin"), 1 << 20),
        scopeOf,
        (millis, task) -> retries.add(task),
        () -> lateFills++);
  }

  private void storeAnalysedGame() {
    AnalysisCacheController first = controller();
    BoardHistoryList game = game();
    for (BoardHistoryNode node : AnalysisCacheController.nodes(game.getStart())) {
      AnalysisPayloads.applyPrimary(node.getData(), analysis(1));
    }
    first.gameOpened(game);
    first.saveAndFlush(5000);
  }

  private static String analysis(int i) {
    return "KataGo "
        + (40 + i)
        + ".0 "
        + (500 + i)
        + " "
        + (1.5 + i)
        + " 20.0 0\n"
        + "move D4 visits 300 winrate 5500 prior 1200 scoreMean 1.50 order 0 pv D4 Q16 info "
        + "move Q16 visits 200 winrate 5300 prior 1100 scoreMean 1.20 order 1 pv Q16 D4";
  }

  @Test
  void resultsOfTheAnalysisEngineAreKeptWhenItRunsTheSameNetwork() {
    Function<BoardHistoryList, AnalysisDiskCache.Scope> scopeOf =
        history -> new AnalysisDiskCache.Scope(scope(history).namespace(), ENGINE, "b18-network");
    BoardHistoryList game = game();
    List<BoardHistoryNode> nodes = AnalysisCacheController.nodes(game.getStart());
    for (BoardHistoryNode node : nodes) {
      BoardData data = node.getData();
      AnalysisPayloads.applyPrimary(data, analysis(1).replace(ENGINE + " ", "Flash_Analyze "));
      data.foundBy(data.bestMoves, "b18-network");
    }
    nodes.get(1).getData().foundBy(nodes.get(1).getData().bestMoves, "b10-network");
    nodes.get(2).getData().bestMoves = new java.util.ArrayList<>(nodes.get(2).getData().bestMoves);
    AnalysisCacheController first = controllerWith(scopeOf);
    first.gameOpened(game);
    first.saveAndFlush(5000);

    assertEquals(nodes.size() - 2, controllerWith(scopeOf).gameOpened(game()));
  }

  @Test
  void aGameOpenedAgainGetsItsAnalysisBackWithoutTheEngine() {
    AnalysisCacheController first = controller();
    BoardHistoryList game = game();
    List<BoardHistoryNode> nodes = AnalysisCacheController.nodes(game.getStart());
    for (int i = 0; i < nodes.size(); i++) {
      AnalysisPayloads.applyPrimary(nodes.get(i).getData(), analysis(i));
    }
    nodes.get(2).getData().isChanged = true; // analysed before a komi change: stale
    assertEquals(0, first.gameOpened(game));
    first.saveAndFlush(5000);

    AnalysisCacheController afterRestart = controller();
    BoardHistoryList again = game();
    assertEquals(nodes.size() - 1, afterRestart.gameOpened(again));
    List<BoardHistoryNode> restored = AnalysisCacheController.nodes(again.getStart());
    BoardData last = restored.get(nodes.size() - 1).getData();
    BoardData original = nodes.get(nodes.size() - 1).getData();
    assertEquals(original.winrate, last.winrate, 1e-9);
    assertEquals(original.getPlayouts(), last.getPlayouts());
    assertEquals(original.scoreMean, last.scoreMean, 1e-9);
    assertEquals(2, last.bestMoves.size());
    assertEquals("D4", last.bestMoves.get(0).coordinate);
    assertFalse(restored.get(2).getData().hasDisplayablePrimaryAnalysis(), "stale not stored");
    afterRestart.saveAndFlush(5000);
  }

  @Test
  void anotherKomiOrNoEngineFindsNothing() {
    storeAnalysedGame();

    AnalysisCacheController otherKomi = controller();
    BoardHistoryList again = game();
    again.getGameInfo().setKomi(6.5);
    assertEquals(0, otherKomi.gameOpened(again));
    otherKomi.saveAndFlush(5000);

    AnalysisCacheController noEngine = controllerWith(history -> null);
    assertEquals(0, noEngine.gameOpened(game()));
    for (int i = 0; i < AnalysisCacheController.MAX_RETRIES; i++) {
      assertEquals(1, retries.size(), "one retry at a time");
      retries.poll().run();
    }
    assertTrue(retries.isEmpty(), "stops retrying after a while");
    noEngine.saveAndFlush(5000);
  }

  @Test
  void aGameOpenedWhileTheEngineStartsIsFilledOnceItIsReady() {
    storeAnalysedGame();
    boolean[] ready = {false};
    AnalysisCacheController controller =
        controllerWith(history -> ready[0] ? scope(history) : null);
    BoardHistoryList game = game();
    assertEquals(0, controller.gameOpened(game));
    assertEquals(0, controller.gameOpened(game), "opened again while starting");
    assertEquals(1, retries.size(), "one retry at a time");
    retries.poll().run();
    assertEquals(1, retries.size(), "still starting: tries again");
    ready[0] = true;
    retries.poll().run();
    assertEquals(1, lateFills);
    assertTrue(retries.isEmpty());
    for (BoardHistoryNode node : AnalysisCacheController.nodes(game.getStart())) {
      assertTrue(node.getData().hasDisplayablePrimaryAnalysis());
    }
    controller.saveAndFlush(5000);
  }

  @Test
  void aGameIsStillFilledWhenTheEngineIsReadyAfterTheRetriesRanOut() {
    storeAnalysedGame();
    boolean[] ready = {false};
    AnalysisCacheController controller =
        controllerWith(history -> ready[0] ? scope(history) : null);
    BoardHistoryList game = game();
    controller.gameOpened(game);
    while (!retries.isEmpty()) retries.poll().run();
    ready[0] = true;

    assertEquals(MOVES.length + 1, controller.gameOpened(game), "asked again once it is ready");
    assertEquals(0, controller.gameOpened(game), "and only once");
    controller.saveAndFlush(5000);
  }

  @Test
  void anotherEnginesResultsAreNotStoredAsThisEngines() {
    AnalysisCacheController first = controller();
    BoardHistoryList game = game();
    for (BoardHistoryNode node : AnalysisCacheController.nodes(game.getStart())) {
      AnalysisPayloads.applyPrimary(
          node.getData(), analysis(1).replaceFirst("^KataGo", "LeelaZero"));
    }
    first.gameOpened(game);
    first.saveAndFlush(5000);
    assertEquals(0, controller().gameOpened(game()));
  }

  @Test
  void aRetryForAGameNoLongerShownDoesNothing() {
    storeAnalysedGame();
    boolean[] ready = {false};
    AnalysisCacheController controller =
        controllerWith(history -> ready[0] ? scope(history) : null);
    BoardHistoryList first = game();
    controller.gameOpened(first);
    Runnable staleRetry = retries.poll();
    ready[0] = true;
    BoardHistoryList second = game();
    assertEquals(MOVES.length + 1, controller.gameOpened(second));
    staleRetry.run();
    assertEquals(0, lateFills);
    assertFalse(first.getStart().getData().hasDisplayablePrimaryAnalysis());
    controller.saveAndFlush(5000);
  }

  @Test
  void openingTheSameGameAgainDoesNothing() {
    AnalysisCacheController controller = controller();
    BoardHistoryList game = game();
    controller.gameOpened(game);
    assertEquals(0, controller.gameOpened(game));
    assertTrue(AnalysisCacheController.nodes(game.getStart()).size() == MOVES.length + 1);
    controller.saveAndFlush(5000);
  }

  private static BoardHistoryList game() {
    BoardHistoryList history = new BoardHistoryList(BoardData.empty(19, 19));
    history.getGameInfo().setKomi(7.5);
    BoardHistoryNode node = history.getStart();
    Stone color = Stone.BLACK;
    for (int[] move : MOVES) {
      BoardData data = BoardData.empty(19, 19);
      System.arraycopy(node.getData().stones, 0, data.stones, 0, data.stones.length);
      data.stones[move[0] * 19 + move[1]] = color;
      data.lastMove = Optional.of(move);
      data.lastMoveColor = color;
      data.blackToPlay = color == Stone.WHITE;
      node = node.add(new BoardHistoryNode(data));
      color = color == Stone.BLACK ? Stone.WHITE : Stone.BLACK;
    }
    return history;
  }
}
