package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import org.junit.jupiter.api.Test;

/** Analysis made before the position changed (an inserted move) stays out of date after a save. */
class SGFStaleAnalysisRoundTripTest {
  private static final String GAME =
      "(;SZ[5];B[aa]LZ[KataGo 45 800 1.5\nmove E5 visits 400 winrate 5000 scoreMean 1.5 order 0"
          + " pv E5 D4];W[bb]LZ[KataGo 55 800 -1.5\nmove D4 visits 400 winrate 5000"
          + " scoreMean -1.5 order 0 pv D4 E5])";

  @Test
  void staleMarkSurvivesSaveAndLoadAndFreshAnalysisStaysFresh() throws Exception {
    try (var ignored = RulesLayerTestHarness.open(5)) {
      BoardHistoryList history = SGFParser.parseSgf(GAME, true);
      BoardData first = history.getStart().next().get().getData();
      assertEquals(800, first.getPlayouts());
      assertFalse(first.isChanged);
      first.isChanged = true;
      Lizzie.board.setHistory(history);

      String saved = SGFParser.saveToString(false);
      assertEquals(1, saved.split("stale=1", -1).length - 1, "only the stale move is marked");

      BoardHistoryList reloaded = SGFParser.parseSgf(saved, true);
      BoardData staleAgain = reloaded.getStart().next().get().getData();
      BoardData fresh = reloaded.getStart().next().get().next().get().getData();
      assertTrue(staleAgain.isChanged, "Re-analyse still redoes it after a reload");
      assertEquals(800, staleAgain.getPlayouts());
      assertEquals("E5", staleAgain.bestMoves.get(0).coordinate);
      assertEquals(1.5, staleAgain.scoreMean);
      assertFalse(fresh.isChanged);
      assertEquals(800, fresh.getPlayouts());
    }
  }
}
