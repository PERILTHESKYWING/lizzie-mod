package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.gui.MoveListFrame;
import java.lang.reflect.Field;
import javax.swing.JComboBox;
import org.junit.jupiter.api.Test;

class MoveListNavigationTest {
  @Test
  void aClickOnTheChartGoesToTheLineItShows() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open(9)) {
      Lizzie.leelaz = null;
      assertTrue(
          SGFParser.loadFromString("(;SZ[9];B[aa](;W[bb];B[cc];W[dd];B[ee])(;W[ff];B[gg];W[hh]))"));
      Board board = env.board();
      MoveListFrame window = window();
      openTheVariation(board);

      window.showBranch.setSelectedIndex(1);
      window.goToShownMove(3);
      assertFalse(board.getHistory().getCurrentHistoryNode().isMainTrunk(), "current line");

      window.showBranch.setSelectedIndex(0);
      window.goToShownMove(3);
      assertTrue(board.getHistory().getCurrentHistoryNode().isMainTrunk(), "main line");
      assertEquals(3, board.getHistory().getMoveNumber());

      window.goToShownMove(-1);
      assertEquals(3, board.getHistory().getMoveNumber(), "beside the chart is no move");
    }
  }

  private static void openTheVariation(Board board) {
    board.goToMoveNumber(1);
    board.nextVariation(1);
    assertFalse(board.getHistory().getCurrentHistoryNode().isMainTrunk());
  }

  private static MoveListFrame window() throws Exception {
    Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    MoveListFrame window =
        (MoveListFrame) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(MoveListFrame.class);
    window.showBranch = new JComboBox<>(new String[] {"Main", "Current"});
    return window;
  }
}
