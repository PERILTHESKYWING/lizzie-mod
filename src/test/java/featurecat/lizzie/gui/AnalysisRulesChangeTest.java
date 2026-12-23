package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.Config;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class AnalysisRulesChangeTest {
  /** Counts the times the results are marked stale. */
  static class CountingBoard extends Board {
    BoardHistoryList game;
    int marked;

    @Override
    public BoardHistoryList getHistory() {
      return game;
    }

    @Override
    public void clearBestMovesAfter(BoardHistoryNode node) {
      assertEquals(game.getStart(), node);
      marked++;
    }
  }

  @Test
  void onlyAChangeOfTheRulesInUseMakesTheResultsStale() throws Exception {
    Config config = allocate(Config.class);
    CountingBoard board = allocate(CountingBoard.class);
    board.game = new BoardHistoryList(BoardData.empty(19, 19));
    config.analysisUseCurrentRules = true;
    config.currentKataGoRules = "chinese";

    AnalysisRulesChange.apply(config, board, () -> config.analysisSpecificRules = "tromp-taylor");
    assertEquals(0, board.marked, "a setting that is not in use");

    AnalysisRulesChange.apply(config, board, () -> config.analysisUseCurrentRules = false);
    assertEquals(1, board.marked, "chinese to tromp-taylor");

    AnalysisRulesChange.apply(config, board, () -> config.analysisSpecificRules = "tromp-taylor");
    assertEquals(1, board.marked, "the same rules again");

    AnalysisRulesChange.apply(config, board, () -> config.analysisSpecificRules = "japanese");
    assertEquals(2, board.marked);

    AnalysisRulesChange.apply(config, null, () -> config.analysisSpecificRules = "chinese");
  }

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return (T) ((Unsafe) field.get(null)).allocateInstance(type);
  }
}
