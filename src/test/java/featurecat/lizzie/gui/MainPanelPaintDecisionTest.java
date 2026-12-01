package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/** A full refresh that is still waiting for its paint is not turned into a partial one. */
class MainPanelPaintDecisionTest {
  private static final int W = 100;
  private static final int H = 80;

  @Test
  void anIncrementalRequestAfterRefreshDoesNotSkipTheFullRedraw() throws Exception {
    DecisionFrame frame = frameWithShownImage();
    BufferedImage target = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    Graphics2D whole = target.createGraphics();
    try {
      SwingUtilities.invokeAndWait(
          () -> {
            // The board moved (a click on the winrate graph, the step after navigation, ...).
            frame.refresh();
            // Before the queued full repaint runs, the winrate graph asks for its own redraw.
            frame.refreshSilentAnalysisProgress();
          });
      assertEquals(
          DirtyRepaint.Paint.FULL,
          frame.paintDecision(whole),
          "otherwise only the graph is redrawn and the board keeps the previous position");
    } finally {
      whole.dispose();
    }
  }

  @Test
  void incrementalRequestsStillPaintIncrementallyOnceTheFullRedrawHappened() throws Exception {
    DecisionFrame frame = frameWithShownImage();
    BufferedImage target = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    Graphics2D whole = target.createGraphics();
    try {
      SwingUtilities.invokeAndWait(frame::refreshSilentAnalysisProgress);
      assertEquals(DirtyRepaint.Paint.INCREMENTAL, frame.paintDecision(whole));
    } finally {
      whole.dispose();
    }
  }

  private static DecisionFrame frameWithShownImage() throws Exception {
    DecisionFrame frame = (DecisionFrame) unsafe().allocateInstance(DecisionFrame.class);
    frame.mainPanel = new JPanel();
    frame.mainPanel.setSize(W, H);
    set(frame, "cachedImage", new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB));
    set(frame, "lastFullRedrawNanos", System.nanoTime()); // a full frame was just drawn
    set(frame, "frameCurrent", true);
    return frame;
  }

  private static void set(LizzieFrame frame, String name, Object value) throws Exception {
    Field field = LizzieFrame.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(frame, value);
  }

  private static sun.misc.Unsafe unsafe() throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return (sun.misc.Unsafe) field.get(null);
  }

  /** A frame built without its constructor; only the repaint bookkeeping is exercised. */
  private static final class DecisionFrame extends LizzieFrame {
    @Override
    public void appendComment() {}

    @Override
    public void requestProblemListRefresh() {}

    @Override
    public void repaint() {}
  }
}
