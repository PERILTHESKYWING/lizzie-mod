package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.lang.reflect.Field;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** The score curve's scale fits every lead that is drawn. */
class WinrateGraphScoreScaleTest {
  private final Config previous = Lizzie.config;

  @BeforeEach
  void config() throws Exception {
    Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    Lizzie.config = (Config) ((Unsafe) unsafe.get(null)).allocateInstance(Config.class);
    Lizzie.config.initialMaxScoreLead = 15;
  }

  @AfterEach
  void restore() {
    Lizzie.config = previous;
  }

  @Test
  void komiAddedToTheCurveIsAddedToItsScaleToo() {
    WinrateGraph graph = new WinrateGraph();
    BoardHistoryNode node = position(30, 100);
    graph.setMaxScoreLead(node, 0);
    assertEquals(30, graph.maxScoreLeadForModeHandoff(), 1e-9);
    graph.setMaxScoreLead(node, 7.5);
    assertEquals(37.5, graph.maxScoreLeadForModeHandoff(), 1e-9, "the peak is not cut off");
    graph.setMaxScoreLead(position(-30, 100), 7.5);
    assertEquals(22.5, graph.maxScoreLeadForModeHandoff(), 1e-9);
  }

  @Test
  void aPositionWithoutAnalysisDoesNotStretchTheScale() {
    WinrateGraph graph = new WinrateGraph();
    graph.setMaxScoreLead(position(80, 0), 0);
    assertEquals(15, graph.maxScoreLeadForModeHandoff(), 1e-9);
  }

  private static BoardHistoryNode position(double blackLead, int playouts) {
    BoardData data = BoardData.empty(19, 19);
    data.scoreMean = data.blackToPlay ? blackLead : -blackLead;
    data.setPlayouts(playouts);
    return new BoardHistoryNode(data);
  }
}
