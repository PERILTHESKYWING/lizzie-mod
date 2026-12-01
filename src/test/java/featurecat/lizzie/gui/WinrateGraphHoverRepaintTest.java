package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import featurecat.lizzie.rules.BoardHistoryNode;
import java.lang.reflect.Field;
import javax.swing.JPanel;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class WinrateGraphHoverRepaintTest {
  @Test
  void movingTheMouseOverTheSameMoveDoesNotRedraw() throws Exception {
    WinrateGraph previousGraph = LizzieFrame.winrateGraph;
    try {
      LizzieFrame.winrateGraph = allocate(WinrateGraph.class);
      LizzieFrame frame = allocate(LizzieFrame.class);
      CountingPanel panel = new CountingPanel();
      frame.mainPanel = panel;
      panel.repaints = 0;
      BoardHistoryNode first = allocate(BoardHistoryNode.class);
      BoardHistoryNode second = allocate(BoardHistoryNode.class);

      frame.hoverWinrateGraph(first);
      assertSame(first, LizzieFrame.winrateGraph.mouseOverNode);
      assertEquals(1, panel.repaints);

      for (int i = 0; i < 50; i++) frame.hoverWinrateGraph(first);
      assertEquals(1, panel.repaints, "hovering the same move must not redraw");

      frame.hoverWinrateGraph(second);
      assertSame(second, LizzieFrame.winrateGraph.mouseOverNode);
      assertEquals(2, panel.repaints);
    } finally {
      LizzieFrame.winrateGraph = previousGraph;
    }
  }

  private static final class CountingPanel extends JPanel {
    int repaints;

    @Override
    public void repaint() {
      repaints++;
    }
  }

  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
  }
}
