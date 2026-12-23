package featurecat.lizzie.gui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.LayoutManager;
import javax.swing.JComponent;
import javax.swing.JPanel;

/** Parts of a study view beside each other: equally wide, or each at its own width. */
final class StudyRow extends JPanel {
  private final boolean equal;
  private final int gap;

  private StudyRow(boolean equal, int gap, JComponent... parts) {
    this.equal = equal;
    this.gap = gap;
    setOpaque(false);
    setLayout(new Side());
    for (JComponent part : parts) add(part);
  }

  static StudyRow equal(int gap, JComponent... parts) {
    return new StudyRow(true, gap, parts);
  }

  static StudyRow natural(int gap, JComponent... parts) {
    return new StudyRow(false, gap, parts);
  }

  private final class Side implements LayoutManager {
    @Override
    public void addLayoutComponent(String name, Component part) {}

    @Override
    public void removeLayoutComponent(Component part) {}

    @Override
    public Dimension preferredLayoutSize(Container parent) {
      int width = 0;
      int height = 0;
      for (Component part : parent.getComponents()) {
        if (!part.isVisible()) continue;
        Dimension size = part.getPreferredSize();
        width += size.width + (width > 0 ? gap : 0);
        height = Math.max(height, size.height);
      }
      return new Dimension(width, height);
    }

    @Override
    public Dimension minimumLayoutSize(Container parent) {
      return new Dimension(0, 0);
    }

    @Override
    public void layoutContainer(Container parent) {
      int count = 0;
      for (Component part : parent.getComponents()) if (part.isVisible()) count++;
      if (count == 0) return;
      int each = (parent.getWidth() - gap * (count - 1)) / count;
      int x = 0;
      for (Component part : parent.getComponents()) {
        if (!part.isVisible()) continue;
        Dimension size = part.getPreferredSize();
        int width = equal ? each : Math.min(size.width, Math.max(0, parent.getWidth() - x));
        part.setBounds(x, (parent.getHeight() - size.height) / 2, width, size.height);
        x += width + gap;
      }
    }
  }
}
