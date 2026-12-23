package featurecat.lizzie.gui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.ScrollPaneConstants;
import javax.swing.ScrollPaneLayout;

/** A scroll pane whose slim bar lies over the page, so that pictures reach the window's edge. */
final class ProgressScroll extends JScrollPane {
  ProgressScroll(Component view) {
    super(
        view,
        ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
        ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    setBorder(null);
    setOpaque(false);
    getViewport().setOpaque(false);
    // copying the old pixels would copy the bar with them
    getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
    JScrollBar bar = getVerticalScrollBar();
    bar.setUI(new SlimScrollBarUI(ProgressStyle.MUTED));
    bar.setOpaque(false);
    setLayout(new Over());
    setComponentZOrder(bar, 0);
  }

  @Override
  public boolean isOptimizedDrawingEnabled() {
    return false;
  }

  private static final class Over extends ScrollPaneLayout.UIResource {
    @Override
    public void layoutContainer(Container parent) {
      super.layoutContainer(parent);
      if (viewport == null) return;
      viewport.setBounds(0, 0, parent.getWidth(), parent.getHeight());
      if (vsb == null || !vsb.isVisible()) return;
      Dimension size = vsb.getPreferredSize();
      vsb.setBounds(parent.getWidth() - size.width, 0, size.width, parent.getHeight());
    }
  }
}
