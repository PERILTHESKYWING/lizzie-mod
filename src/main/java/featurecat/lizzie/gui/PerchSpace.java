package featurecat.lizzie.gui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JLayeredPane;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;

/**
 * Finds the room for Clawd's perch at the top of the main window: the widest-enough stretch, the
 * rightmost one, where neither the menu strip nor the toolbar has a control. The perch spans both
 * strips, so Clawd stands on the toolbar's bottom edge and his hops stay over empty strip.
 */
final class PerchSpace {
  private PerchSpace() {}

  /**
   * The rightmost free stretch at least {@code minWidth} wide across the visible {@code strips}, in
   * {@code base} coordinates, or null when there is none.
   */
  static Rectangle free(Container base, int minWidth, Component... strips) {
    Rectangle area = null;
    List<Rectangle> taken = new ArrayList<>();
    for (Component strip : strips) {
      if (strip == null || !strip.isVisible() || strip.getWidth() <= 0 || strip.getHeight() <= 0) {
        continue;
      }
      Rectangle bounds =
          SwingUtilities.convertRectangle(strip.getParent(), strip.getBounds(), base);
      area = area == null ? bounds : area.union(bounds);
      collect(strip, base, taken);
    }
    if (area == null) {
      return null;
    }
    int right = Math.min(area.x + area.width, base.getWidth());
    return gap(area.x, right, taken, minWidth, area.y, area.height);
  }

  /**
   * The rightmost stretch between {@code left} and {@code right} that no rectangle in {@code taken}
   * covers and that is at least {@code minWidth} wide, as a rectangle from {@code top} {@code
   * height} high; null when there is none.
   */
  static Rectangle gap(
      int left, int right, List<Rectangle> taken, int minWidth, int top, int height) {
    List<int[]> spans = new ArrayList<>();
    for (Rectangle r : taken) {
      int from = Math.max(left, r.x);
      int to = Math.min(right, r.x + r.width);
      if (to > from) {
        spans.add(new int[] {from, to});
      }
    }
    spans.sort((a, b) -> Integer.compare(a[0], b[0]));
    Rectangle best = null;
    int cursor = left;
    for (int[] span : spans) {
      if (span[0] - cursor >= minWidth) {
        best = new Rectangle(cursor, top, span[0] - cursor, height);
      }
      cursor = Math.max(cursor, span[1]);
    }
    if (right - cursor >= minWidth) {
      best = new Rectangle(cursor, top, right - cursor, height);
    }
    return best;
  }

  private static void collect(Component component, Container base, List<Rectangle> taken) {
    if (!component.isVisible() || component.getWidth() <= 0 || component.getHeight() <= 0) {
      return;
    }
    if (component instanceof Box.Filler || component instanceof ClawdPerch) {
      return;
    }
    boolean holder =
        component instanceof JPanel
            || component instanceof JMenuBar
            || component instanceof JToolBar
            || component instanceof JLayeredPane
            || component instanceof Box;
    if (holder && ((Container) component).getComponentCount() > 0) {
      for (Component child : ((Container) component).getComponents()) {
        collect(child, base, taken);
      }
      return;
    }
    if (holder) {
      return; // an empty holder takes no room
    }
    taken.add(SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), base));
  }
}
