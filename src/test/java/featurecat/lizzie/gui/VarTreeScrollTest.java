package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class VarTreeScrollTest {
  @Test
  void theCurrentMoveIsInTheMiddle() {
    assertEquals(0, VarTreeScroll.value(100, 200, 1000, 1000));
    assertEquals(400, VarTreeScroll.value(500, 200, 1000, 1000));
    assertEquals(200, VarTreeScroll.value(500, 200, 1000, 500), "a bar in scaled pixels");
    assertEquals(0, VarTreeScroll.value(500, 200, 0, 0));
  }

  @Test
  void aTreeThatHasJustGrownIsScrolledToo() throws Exception {
    JPanel tree = new JPanel();
    JScrollPane pane = new JScrollPane(tree);
    SwingUtilities.invokeAndWait(
        () -> {
          tree.setPreferredSize(new Dimension(50, 50));
          pane.addNotify(); // or validate() has nothing to lay out
          pane.setSize(100, 200);
          pane.validate();
          tree.setPreferredSize(new Dimension(50, 1000));
          tree.revalidate();
        });
    follow(pane, false);
    int value = pane.getVerticalScrollBar().getValue();
    assertTrue(Math.abs(value - 400) <= 5, "value " + value);

    follow(pane, true);
    int end =
        pane.getVerticalScrollBar().getMaximum()
            - pane.getVerticalScrollBar().getModel().getExtent();
    assertEquals(end, pane.getVerticalScrollBar().getValue());
  }

  private static void follow(JScrollPane pane, boolean toEnd) throws Exception {
    VarTreeScroll.follow(
        pane, new Point(20, 500), new Dimension(50, 1000), new Dimension(100, 200), toEnd);
    SwingUtilities.invokeAndWait(() -> {});
  }
}
