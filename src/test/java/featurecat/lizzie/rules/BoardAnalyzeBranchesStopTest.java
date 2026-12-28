package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import org.junit.jupiter.api.Test;

class BoardAnalyzeBranchesStopTest {
  @Test
  void stoppedInAVariationTheBoardStaysThere() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.leelaz = null;
      assertTrue(SGFParser.loadFromString("(;FF[4]SZ[5];B[aa](;W[bb];B[cc])(;W[dd]))"));
      BoardHistoryNode start = env.board().getHistory().getStart();
      BoardHistoryNode first = start.next().orElseThrow();
      BoardHistoryNode variation = first.getVariations().get(1);
      start.analyzed = true;
      first.analyzed = true;
      variation.analyzed = false;
      Lizzie.config.autoAnaEndMove = -1;
      Lizzie.config.isAutoAna = false; // stopped while the variation was being analysed

      assertFalse(env.board().analyzeAllNodesAfter(start));

      assertSame(variation, env.board().getHistory().getCurrentHistoryNode());
    }
  }
}
