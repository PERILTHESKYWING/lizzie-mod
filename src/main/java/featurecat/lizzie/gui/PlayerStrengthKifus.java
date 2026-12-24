package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.OpeningDatabase;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/**
 * The player strength window's choice of kifus: the library's collections (the ones K shows) with a
 * tick each, or all of them. The drop-down stays open while collections are ticked, and every tick
 * takes effect at once.
 */
final class PlayerStrengthKifus extends JButton {
  private final Function<String, String> text;
  private final Consumer<Set<Integer>> onChange;
  private List<OpeningDatabase.Collection> collections = List.of();
  private Set<Integer> selected;

  /** Different games per choice, as the library answered: a game can be in several collections. */
  private final Map<Set<Integer>, Integer> counted = new HashMap<>();

  private JPopupMenu popup;

  PlayerStrengthKifus(
      Set<Integer> selected, Function<String, String> text, Consumer<Set<Integer>> onChange) {
    this.selected = new LinkedHashSet<>(selected);
    this.text = text;
    this.onChange = onChange;
    PlayerStrengthStyle.quiet(this);
    setHorizontalAlignment(SwingConstants.LEFT);
    setToolTipText(text.apply("rating.kifusTip"));
    addActionListener(e -> showMenu());
    showLabel();
  }

  /** The library's collections changed (opened, imported into, or renamed in K). */
  void setCollections(List<OpeningDatabase.Collection> list) {
    if (!collections.equals(list)) counted.clear();
    collections = List.copyOf(list);
    Set<Integer> ids = new LinkedHashSet<>();
    for (OpeningDatabase.Collection c : list) ids.add(c.id());
    // a collection deleted in K is no longer chosen; none left means all
    selected.retainAll(ids);
    showLabel();
  }

  /** The collections chosen; empty means all. */
  Set<Integer> selected() {
    return Set.copyOf(selected);
  }

  /** Chooses collections (a fresh import) as if they had been ticked. */
  void choose(Set<Integer> ids) {
    selected = new LinkedHashSet<>(ids);
    showLabel();
    onChange.accept(selected());
  }

  /** The library found this many different games in the collections {@code chosen}. */
  void setCounted(Set<Integer> chosen, int games) {
    counted.put(Set.copyOf(chosen), games);
    showLabel();
  }

  /** Different games in these collections (none = all); until the library answers, their sum. */
  private int games(Set<Integer> chosen) {
    Integer known = counted.get(chosen);
    if (known != null) return known;
    int n = 0;
    for (OpeningDatabase.Collection c : collections) {
      if (chosen.isEmpty() || chosen.contains(c.id())) n += c.games();
    }
    return n;
  }

  private void showLabel() {
    String label;
    if (selected.isEmpty()) {
      label = MessageFormat.format(text.apply("rating.kifusAll"), count(games(Set.of())));
    } else if (selected.size() == 1) {
      String name =
          collections.stream()
              .filter(c -> selected.contains(c.id()))
              .map(OpeningDatabase.Collection::name)
              .findFirst()
              .orElse("");
      label = MessageFormat.format(text.apply("rating.kifusOne"), name, count(games(selected)));
    } else {
      label =
          MessageFormat.format(
              text.apply("rating.kifusSome"), selected.size(), count(games(selected)));
    }
    setText(label + "  ▾");
  }

  private static String count(int n) {
    return String.format(Locale.ROOT, "%,d", n);
  }

  // ---- the drop-down

  private void showMenu() {
    popup = new JPopupMenu();
    popup.setBorder(BorderFactory.createLineBorder(ExplorerTheme.BORDER));
    popup.setBackground(ExplorerTheme.HEADER);
    JPanel rows = new JPanel();
    rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
    rows.setBackground(ExplorerTheme.HEADER);
    rows.setBorder(BorderFactory.createEmptyBorder(6, 0, 6, 0));
    List<Row> all = new ArrayList<>();
    Row everything = new Row(text.apply("rating.kifusEvery"), games(Set.of()), null, all);
    rows.add(everything);
    rows.add(Box.createVerticalStrut(4));
    for (OpeningDatabase.Collection c : collections) {
      Row r = new Row(c.name(), c.games(), c.id(), all);
      rows.add(r);
    }
    if (collections.isEmpty()) {
      JLabel none = new JLabel(text.apply("rating.kifusNone"));
      ExplorerTheme.label(none, true, 14f, Font.PLAIN);
      none.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
      rows.add(none);
    }
    JScrollPane scroll = PlayerStrengthStyle.scroll(new JScrollPane(rows));
    scroll.setBorder(BorderFactory.createEmptyBorder());
    scroll.getViewport().setBackground(ExplorerTheme.HEADER);
    int height = Math.min(rows.getPreferredSize().height, 12 * Row.HEIGHT + 20);
    int width = Math.max(getWidth(), Math.min(460, rows.getPreferredSize().width + 20));
    scroll.setPreferredSize(new Dimension(width, height + 2));
    popup.add(scroll);
    for (Row r : all) r.refresh();
    popup.show(this, 0, getHeight() + 2);
  }

  /** One collection (or "all") in the drop-down: a tick, its name and its number of games. */
  private final class Row extends JPanel {
    static final int HEIGHT = 34;
    private final Integer id;
    private final JLabel name = new JLabel();
    private final List<Row> all;

    Row(String label, int games, Integer id, List<Row> all) {
      super(new BorderLayout(10, 0));
      this.id = id;
      this.all = all;
      all.add(this);
      setOpaque(true);
      setBackground(ExplorerTheme.HEADER);
      setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 14));
      setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
      setPreferredSize(new Dimension(320, HEIGHT));
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      name.setText(label);
      ExplorerTheme.label(name, false, 14f, id == null ? Font.BOLD : Font.PLAIN);
      name.setIconTextGap(10);
      JLabel count = new JLabel(String.format(Locale.ROOT, "%,d", games));
      ExplorerTheme.label(count, true, 14f, Font.PLAIN);
      add(name, BorderLayout.CENTER);
      add(count, BorderLayout.EAST);
      addMouseListener(
          new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
              if (SwingUtilities.isLeftMouseButton(e)) toggle();
            }

            @Override
            public void mouseEntered(MouseEvent e) {
              setBackground(ExplorerTheme.TRACK);
            }

            @Override
            public void mouseExited(MouseEvent e) {
              setBackground(ExplorerTheme.HEADER);
            }
          });
    }

    boolean ticked() {
      return id == null ? selected.isEmpty() : selected.contains(id);
    }

    void refresh() {
      name.setIcon(new Tick(ticked()));
      repaint();
    }

    private void toggle() {
      if (id == null) {
        selected.clear();
      } else if (!selected.remove(id)) {
        selected.add(id);
      }
      // ticking every collection is the same as all of them
      if (selected.size() == collections.size()) selected.clear();
      for (Row r : all) r.refresh();
      showLabel();
      onChange.accept(selected());
    }
  }

  /** A square tick box in the window's colours. */
  record Tick(boolean on) implements Icon {
    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
      Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      if (on) {
        g2.setColor(PlayerStrengthRows.SELECTED);
        g2.fillRoundRect(x, y, 16, 16, 4, 4);
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawPolyline(new int[] {x + 4, x + 7, x + 12}, new int[] {y + 8, y + 11, y + 5}, 3);
      } else {
        g2.setColor(ExplorerTheme.MUTED);
        g2.setStroke(new BasicStroke(1.4f));
        g2.drawRoundRect(x, y, 15, 15, 4, 4);
      }
      g2.dispose();
    }

    @Override
    public int getIconWidth() {
      return 17;
    }

    @Override
    public int getIconHeight() {
      return 17;
    }
  }
}
