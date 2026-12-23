package featurecat.lizzie.gui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;

/**
 * The parts of a study view under each other, each as wide as the column and as high as it needs at
 * that width.
 */
final class StudyColumn extends JPanel implements Scrollable {
  /** A part whose height depends on its width, such as wrapped text. */
  interface ByWidth {
    int heightFor(int width);
  }

  private final Map<Component, Integer> gaps = new HashMap<>();
  private final int side;

  StudyColumn() {
    this(0);
  }

  /**
   * @param side the empty border left and right of the parts
   */
  StudyColumn(int side) {
    this.side = side;
    setOpaque(false);
    setLayout(new Stack());
  }

  /** Adds {@code part} with {@code gap} pixels above it. */
  StudyColumn put(JComponent part, int gap) {
    gaps.put(part, gap);
    add(part);
    return this;
  }

  void clear() {
    gaps.clear();
    removeAll();
  }

  int heightFor(int width) {
    Insets border = getInsets();
    int height = border.top + border.bottom;
    for (Component part : getComponents()) {
      if (!part.isVisible()) continue;
      int own = height(part, width - 2 * side);
      if (own > 0) height += gaps.getOrDefault(part, 0) + own;
    }
    return height;
  }

  private static int height(Component part, int width) {
    if (part instanceof ByWidth text) return text.heightFor(width);
    if (part instanceof StudyColumn column) return column.heightFor(width);
    return part.getPreferredSize().height;
  }

  /** This column in a scroll pane that shows its bar only when needed. */
  JScrollPane scrolling() {
    JScrollPane pane = new JScrollPane(this);
    pane.setBorder(null);
    pane.setOpaque(false);
    pane.getViewport().setOpaque(false);
    pane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    pane.getVerticalScrollBar().setUI(new SlimScrollBarUI());
    pane.getVerticalScrollBar().setOpaque(false);
    pane.getVerticalScrollBar().setUnitIncrement(24);
    return pane;
  }

  @Override
  public Dimension getPreferredScrollableViewportSize() {
    return getPreferredSize();
  }

  @Override
  public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
    return 24;
  }

  @Override
  public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
    return visible.height;
  }

  @Override
  public boolean getScrollableTracksViewportWidth() {
    return true;
  }

  @Override
  public boolean getScrollableTracksViewportHeight() {
    return false;
  }

  private final class Stack implements LayoutManager {
    @Override
    public void addLayoutComponent(String name, Component part) {}

    @Override
    public void removeLayoutComponent(Component part) {
      gaps.remove(part);
    }

    @Override
    public Dimension preferredLayoutSize(Container parent) {
      int width = parent.getWidth() > 0 ? parent.getWidth() : 320;
      return new Dimension(width, heightFor(width));
    }

    @Override
    public Dimension minimumLayoutSize(Container parent) {
      return new Dimension(0, 0);
    }

    @Override
    public void layoutContainer(Container parent) {
      int width = parent.getWidth() - 2 * side;
      int y = parent.getInsets().top;
      for (Component part : parent.getComponents()) {
        if (!part.isVisible()) continue;
        int height = height(part, width);
        if (height <= 0) {
          part.setBounds(side, y, width, 0);
          continue;
        }
        y += gaps.getOrDefault(part, 0);
        part.setBounds(side, y, width, height);
        y += height;
      }
    }
  }
}
