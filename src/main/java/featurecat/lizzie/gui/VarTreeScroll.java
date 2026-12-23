package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.Point;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/** Keeps the current move of the variation tree in view when the tree is drawn anew. */
final class VarTreeScroll {
  private VarTreeScroll() {}

  /**
   * Scrolls so that {@code current} is in the middle, once the pane is laid out for the new tree.
   * All sizes are in the tree picture's own pixels; may be called from any thread.
   *
   * @param toEnd go to the last move of the tree instead, for a game that is still being played
   */
  static void follow(
      JScrollPane pane, Point current, Dimension tree, Dimension view, boolean toEnd) {
    SwingUtilities.invokeLater(
        () -> {
          pane.validate();
          JScrollBar across = pane.getHorizontalScrollBar();
          across.setValue(value(current.x, view.width, tree.width, across.getMaximum()));
          JScrollBar down = pane.getVerticalScrollBar();
          down.setValue(
              toEnd
                  ? down.getMaximum()
                  : value(current.y, view.height, tree.height, down.getMaximum()));
        });
  }

  /** The scroll bar's value for a tree of {@code tree} pixels that the bar spans to its maximum. */
  static int value(int current, int view, int tree, int maximum) {
    if (tree <= 0 || current <= view / 2) return 0;
    return (int) ((current - view / 2f) / tree * maximum);
  }
}
