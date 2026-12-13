package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import org.junit.jupiter.api.Test;

/** Engine names with spaces in an analysis header (whole-game deep analysis in English). */
class SgfAnalysisHeaderTest {
  private static final String LEGACY =
      "(;SZ[5];B[aa]LZ[Whole-game deep analysis 45.0 500 1.5 10.0 0.0 rootVisits=500\n"
          + "move E5 visits 250 winrate 5500 prior 3000 scoreMean 1.50 order 0 pv E5 D4]"
          + ";W[bb]LZ[KataGo 55.0 800 -1.5 9.0 0.0\n"
          + "move D4 visits 400 winrate 4500 prior 3000 scoreMean -1.5 order 0 pv D4 E5])";

  @Test
  void aNameWrittenWithSpacesIsJoinedBackOnlyWhenWinrateAndPlayoutsFollowIt() {
    assertArrayEquals(
        new String[] {"Whole-gamedeepanalysis", "45.0", "500", "1.5", "rootVisits=500"},
        SgfAnalysisHeader.tokens("Whole-game deep analysis 45.0 500 1.5 rootVisits=500"));
    assertArrayEquals(
        new String[] {"KataGo40b", "45.0", "12.3k"},
        SgfAnalysisHeader.tokens("KataGo 40 b 45.0 12.3k"));
    assertArrayEquals(
        new String[] {"KataGo", "45.0", "500", "1.5", "10.0", "0.0"},
        SgfAnalysisHeader.tokens(" KataGo 45.0 500 1.5 10.0 0.0 "));
    assertArrayEquals(
        new String[] {"broken", "header", "here"}, SgfAnalysisHeader.tokens("broken header here"));
    assertEquals("Whole-gamedeepanalysis", SgfAnalysisHeader.name("Whole-game deep analysis"));
    assertEquals("-", SgfAnalysisHeader.name(" "), "an empty name would shift the winrate");
    assertEquals("-", SgfAnalysisHeader.name(null));
  }

  @Test
  void deepAnalysisSavedWithASpacedNameReopensWithItsWinratesAndScores() throws Exception {
    try (var ignored = RulesLayerTestHarness.open(5)) {
      BoardHistoryList history = SGFParser.parseSgf(LEGACY, true);
      BoardData deep = history.getStart().next().get().getData();

      assertEquals(55.0, deep.winrate, 1e-9, "not 50% for every move");
      assertEquals(500, deep.getPlayouts());
      assertEquals(1.5, deep.scoreMean, 1e-9);
      assertEquals(10.0, deep.scoreStdev, 1e-9);
      assertEquals(0.0, deep.pda, 1e-9, "a wrong PDA let live analysis overwrite the result");
      assertEquals("E5", deep.bestMoves.get(0).coordinate);
      assertEquals("Whole-gamedeepanalysis", deep.engineName);
    }
  }

  @Test
  void theSecondEngineAndTheAnalysisCacheReadSpacedNamesToo() throws Exception {
    try (var ignored = RulesLayerTestHarness.open(5)) {
      String payload =
          "Whole-game deep analysis 45.0 500 1.5 10.0 0.0 rootVisits=500\n"
              + "move E5 visits 250 winrate 5500 prior 3000 scoreMean 1.50 order 0 pv E5 D4";
      BoardData cached = BoardData.empty(5, 5);
      AnalysisPayloads.applyPrimary(cached, payload);
      BoardData second = BoardData.empty(5, 5);
      SGFParser.applyAnalysisTagOnDetachedHistory(second, "LZ2", payload);

      assertEquals(55.0, cached.winrate, 1e-9);
      assertEquals(0.0, cached.pda, 1e-9);
      assertEquals(500, second.getPlayouts2());
      assertEquals(0.0, second.pda2, 1e-9);
    }
  }

  @Test
  void aSpacedEngineNameIsSavedWithoutSpacesAndReadsBackTheSame() throws Exception {
    try (var ignored = RulesLayerTestHarness.open(5)) {
      BoardHistoryList history = SGFParser.parseSgf(LEGACY, true);
      BoardData deep = history.getStart().next().get().getData();
      deep.engineName = "Whole-game deep analysis";
      Lizzie.board.setHistory(history);

      String saved = SGFParser.saveToString(false);
      assertTrue(saved.contains("LZ[Whole-gamedeepanalysis 45.0 500 "), saved);
      assertFalse(saved.contains("Whole-game deep analysis 45"), saved);

      BoardData reloaded = SGFParser.parseSgf(saved, true).getStart().next().get().getData();
      assertEquals(55.0, reloaded.winrate, 1e-9);
      assertEquals(500, reloaded.getPlayouts());
      assertEquals(1.5, reloaded.scoreMean, 1e-9);
      assertEquals(0.0, reloaded.pda, 1e-9);
    }
  }
}
