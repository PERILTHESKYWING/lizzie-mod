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
import java.util.List;
import java.util.Optional;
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

  private AnalysisCacheController controller(String komiNamespaceOverride) {
    return new AnalysisCacheController(
        new AnalysisDiskCache(dir.resolve("positions.bin"), 1 << 20),
        history ->
            komiNamespaceOverride != null
                ? komiNamespaceOverride
                : AnalysisDiskCache.namespace(
                    history.getGameInfo().getKomi(), "rules", "b18-network"));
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
  void aGameOpenedAgainGetsItsAnalysisBackWithoutTheEngine() {
    AnalysisCacheController first = controller(null);
    BoardHistoryList game = game();
    List<BoardHistoryNode> nodes = AnalysisCacheController.nodes(game.getStart());
    for (int i = 0; i < nodes.size(); i++) {
      AnalysisPayloads.applyPrimary(nodes.get(i).getData(), analysis(i));
    }
    nodes.get(2).getData().isChanged = true; // analysed before a komi change: stale
    assertEquals(0, first.gameOpened(game));
    first.saveAndFlush(5000);

    AnalysisCacheController afterRestart = controller(null);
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
    AnalysisCacheController first = controller(null);
    BoardHistoryList game = game();
    for (BoardHistoryNode node : AnalysisCacheController.nodes(game.getStart())) {
      AnalysisPayloads.applyPrimary(node.getData(), analysis(1));
    }
    first.gameOpened(game);
    first.saveAndFlush(5000);

    AnalysisCacheController otherKomi = controller(null);
    BoardHistoryList again = game();
    again.getGameInfo().setKomi(6.5);
    assertEquals(0, otherKomi.gameOpened(again));
    otherKomi.saveAndFlush(5000);

    AnalysisCacheController noEngine =
        new AnalysisCacheController(
            new AnalysisDiskCache(dir.resolve("positions.bin"), 1 << 20), history -> null);
    assertEquals(0, noEngine.gameOpened(game()));
    noEngine.saveAndFlush(5000);
  }

  @Test
  void openingTheSameGameAgainDoesNothing() {
    AnalysisCacheController controller = controller(null);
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
