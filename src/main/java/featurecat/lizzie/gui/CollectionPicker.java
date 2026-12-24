package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.OpeningDatabase;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.UIManager;

/**
 * The Opening Explorer's collections drop-down. It stays open while collections are ticked: a click
 * ticks one, pressing and swiping over the list ticks (or unticks) every row passed over.
 * "Combine…" merges the ticked collections into one.
 */
final class CollectionPicker {
  /** What the picker reports. */
  interface Listener {
    /** The ticked collections changed; empty means all collections. */
    void selected(Set<Integer> ids);

    /** The user asked to combine these collections (two or more). */
    void combine(List<OpeningDatabase.Collection> chosen);
  }

  private final Listener listener;
  private final JPopupMenu popup = new JPopupMenu();
  private final SwipeTickList<OpeningDatabase.Collection> rows;
  private final JButton combine;
  private final JCheckBox all;

  CollectionPicker(
      List<OpeningDatabase.Collection> collections,
      Set<Integer> selected,
      Function<String, String> text,
      Listener listener) {
    this.listener = listener;
    rows =
        new SwipeTickList<>(
            collections,
            c -> selected.contains(c.id()),
            c -> c.name() + "  (" + String.format(Locale.ROOT, "%,d", c.games()) + ")",
            this::changed);
    JList<OpeningDatabase.Collection> list = rows.component();
    list.setVisibleRowCount(Math.max(1, Math.min(14, collections.size())));

    all = new JFontCheckBox(text.apply("collectionsAll"), selected.isEmpty());
    all.setFocusable(false);
    all.addActionListener(
        e -> {
          rows.tickFirst(0);
          changed();
        });

    combine = new JFontButton(text.apply("combineCollections"));
    combine.setFocusable(false);
    combine.addActionListener(
        e -> {
          List<OpeningDatabase.Collection> chosen = rows.ticked();
          if (chosen.size() < 2) return;
          popup.setVisible(false);
          listener.combine(chosen);
        });

    JScrollPane scroll = new JScrollPane(list);
    // Wrapped to the list's width, so a long hint (or language) does not widen or clip the menu.
    int width = Math.max(200, scroll.getPreferredSize().width);
    JLabel hint =
        new JLabel(
            "<html><div style='width:"
                + width
                + "px'>"
                + escape(text.apply("collectionsHint"))
                + "</div></html>");
    Color grey = UIManager.getColor("Label.disabledForeground");
    if (grey != null) hint.setForeground(grey);
    JPanel top = new JPanel();
    top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
    all.setAlignmentX(Component.LEFT_ALIGNMENT);
    hint.setAlignmentX(Component.LEFT_ALIGNMENT);
    top.add(all);
    top.add(hint);
    JPanel bottom = new JPanel(new BorderLayout());
    bottom.add(combine, BorderLayout.EAST);
    JPanel content = new JPanel(new BorderLayout(0, 4));
    content.setBorder(BorderFactory.createEmptyBorder(4, 6, 6, 6));
    content.add(top, BorderLayout.NORTH);
    content.add(scroll, BorderLayout.CENTER);
    content.add(bottom, BorderLayout.SOUTH);
    popup.add(content);
    updateControls();
  }

  void show(Component anchor) {
    popup.show(anchor, 0, anchor.getHeight());
  }

  private static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private void changed() {
    Set<Integer> ids = new LinkedHashSet<>();
    for (OpeningDatabase.Collection c : rows.ticked()) ids.add(c.id());
    updateControls();
    listener.selected(ids);
  }

  private void updateControls() {
    List<OpeningDatabase.Collection> chosen = rows.ticked();
    all.setSelected(chosen.isEmpty());
    combine.setEnabled(chosen.size() >= 2);
  }
}
