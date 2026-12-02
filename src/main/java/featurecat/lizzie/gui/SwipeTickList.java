package featurecat.lizzie.gui;

import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.swing.JCheckBox;
import javax.swing.JList;
import javax.swing.ListSelectionModel;

/**
 * A list of tick boxes ticked with {@link SwipeTicks}: a click ticks (or unticks) one row, pressing
 * and swiping ticks every row passed over. {@code changed} runs once per click or swipe, when the
 * button is released.
 */
final class SwipeTickList<T> {
  private final List<T> items;
  private final SwipeTicks ticks;
  private final JList<T> list;

  @SuppressWarnings("unchecked")
  SwipeTickList(List<T> items, Predicate<T> ticked, Function<T, String> label, Runnable changed) {
    this.items = List.copyOf(items);
    boolean[] state = new boolean[this.items.size()];
    for (int i = 0; i < state.length; i++) state[i] = ticked.test(this.items.get(i));
    ticks = new SwipeTicks(state);
    list = new JList<>((T[]) this.items.toArray());
    list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    list.setFocusable(false);
    list.setCellRenderer(
        (l, item, index, isSelected, focused) -> {
          JCheckBox row = new JCheckBox(label.apply(item), ticks.ticked(index));
          row.setOpaque(true);
          row.setBackground(l.getBackground());
          row.setForeground(l.getForeground());
          return row;
        });
    MouseAdapter swipe =
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent e) {
            int row = rowAt(e);
            if (row < 0) return;
            ticks.press(row);
            list.repaint();
          }

          @Override
          public void mouseDragged(MouseEvent e) {
            if (!ticks.swiping()) return;
            int row = rowAt(e);
            ticks.drag(row);
            if (row >= 0) list.ensureIndexIsVisible(row);
            list.repaint();
          }

          @Override
          public void mouseReleased(MouseEvent e) {
            if (!ticks.swiping()) return;
            ticks.release();
            list.repaint();
            changed.run();
          }
        };
    list.addMouseListener(swipe);
    list.addMouseMotionListener(swipe);
  }

  JList<T> component() {
    return list;
  }

  List<T> ticked() {
    List<T> chosen = new ArrayList<>();
    for (int i = 0; i < items.size(); i++) {
      if (ticks.ticked(i)) chosen.add(items.get(i));
    }
    return chosen;
  }

  /** Ticks the first {@code n} rows and unticks the rest; 0 unticks every row. */
  void tickFirst(int n) {
    for (int i = 0; i < items.size(); i++) ticks.set(i, i < n);
    list.repaint();
  }

  private int rowAt(MouseEvent e) {
    int row = list.locationToIndex(e.getPoint());
    if (row < 0 || !list.getCellBounds(row, row).contains(e.getPoint())) {
      // Above or below the rows while swiping: the nearest end row.
      if (row >= 0 && ticks.swiping()) return e.getY() < 0 ? 0 : row;
      return -1;
    }
    return row;
  }
}
