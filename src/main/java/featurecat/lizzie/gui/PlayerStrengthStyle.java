package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * Controls of the player strength window drawn in the explorer's dark colours whatever the look and
 * feel (the system one paints its own light buttons, combo boxes and table headers).
 */
final class PlayerStrengthStyle {
  static final Color SCROLL_THUMB = new Color(0x6B, 0x70, 0x78);

  private PlayerStrengthStyle() {}

  /** The one strong button: white on the selection green. */
  static JButton primary(JButton b) {
    b.setUI(new FlatUI());
    b.setFocusable(false);
    b.setFont(b.getFont().deriveFont(Font.BOLD, 13f));
    b.setBackground(PlayerStrengthRows.SELECTED);
    b.setForeground(Color.WHITE);
    b.setOpaque(true);
    b.setBorder(BorderFactory.createEmptyBorder(7, 16, 7, 16));
    hover(b, PlayerStrengthRows.SELECTED, XianjingStyle.room(new Color(0x37, 0x7D, 0x6E)));
    return b;
  }

  /** A quiet button on a dark surface: a thin border, light text. */
  static JButton quiet(JButton b) {
    b.setUI(new FlatUI());
    b.setFocusable(false);
    b.setBackground(ExplorerTheme.HEADER);
    b.setForeground(ExplorerTheme.TEXT);
    b.setOpaque(true);
    b.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(ExplorerTheme.BORDER),
            BorderFactory.createEmptyBorder(5, 10, 5, 10)));
    hover(b, ExplorerTheme.HEADER, ExplorerTheme.TRACK);
    return b;
  }

  /** A one-pixel divider in the border colour (the look and feel's own is a bright line). */
  static void thinDivider(JSplitPane split) {
    split.setUI(
        new BasicSplitPaneUI() {
          @Override
          public BasicSplitPaneDivider createDefaultDivider() {
            return new BasicSplitPaneDivider(this) {
              @Override
              public void paint(Graphics g) {
                g.setColor(ExplorerTheme.BORDER);
                g.fillRect(0, 0, getWidth(), getHeight());
              }
            };
          }
        });
    split.setBorder(BorderFactory.createEmptyBorder());
    split.setDividerSize(1);
  }

  private static void hover(JButton b, Color normal, Color over) {
    b.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseEntered(MouseEvent e) {
            if (b.isEnabled()) b.setBackground(over);
          }

          @Override
          public void mouseExited(MouseEvent e) {
            b.setBackground(normal);
          }
        });
  }

  /** Paints a disabled button's text dimmed instead of etched. */
  static final class FlatUI extends BasicButtonUI {
    @Override
    protected void paintText(
        Graphics g, javax.swing.JComponent c, java.awt.Rectangle textRect, String text) {
      javax.swing.AbstractButton b = (javax.swing.AbstractButton) c;
      Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      Color fg = b.getForeground();
      g2.setColor(b.isEnabled() ? fg : new Color(fg.getRed(), fg.getGreen(), fg.getBlue(), 90));
      g2.setFont(b.getFont());
      java.awt.FontMetrics fm = g2.getFontMetrics();
      g2.drawString(text, textRect.x, textRect.y + fm.getAscent());
      g2.dispose();
    }
  }

  /** A button that shows its choice with ▾ and offers the others in a menu. */
  static final class Choice extends JButton {
    private final String[] items;
    private int selected;

    Choice(String[] items, int selected, IntConsumer onPick) {
      this.items = items;
      this.selected = selected;
      quiet(this);
      setHorizontalAlignment(SwingConstants.LEFT);
      update();
      addActionListener(
          e -> {
            JPopupMenu menu = new JPopupMenu();
            for (int i = 0; i < items.length; i++) {
              int index = i;
              JCheckBoxMenuItem item = new JCheckBoxMenuItem(items[i], i == this.selected);
              item.addActionListener(
                  a -> {
                    this.selected = index;
                    update();
                    onPick.accept(index);
                  });
              menu.add(item);
            }
            DarkMenu.style(menu).show(this, 0, getHeight());
          });
    }

    int selected() {
      return selected;
    }

    private void update() {
      setText(items[selected] + "  ▾");
    }
  }

  /** A dark search field that shows its hint while empty. */
  static final class Search extends JTextField {
    private final String hint;

    Search(String hint) {
      this.hint = hint;
      setToolTipText(hint);
      setBackground(ExplorerTheme.HEADER);
      setForeground(ExplorerTheme.TEXT);
      setCaretColor(ExplorerTheme.TEXT);
      setBorder(
          BorderFactory.createCompoundBorder(
              BorderFactory.createLineBorder(ExplorerTheme.BORDER),
              BorderFactory.createEmptyBorder(5, 8, 5, 8)));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      super.paintComponent(graphics);
      if (!getText().isEmpty()) return;
      Graphics2D g = (Graphics2D) graphics.create();
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setColor(ExplorerTheme.MUTED);
      g.setFont(getFont());
      int y = (getHeight() + g.getFontMetrics().getAscent() - g.getFontMetrics().getDescent()) / 2;
      g.drawString(hint, getInsets().left, y);
      g.dispose();
    }
  }

  /** Slim dark scroll bars on both sides and a dark corner. */
  static JScrollPane scroll(JScrollPane scroll) {
    scroll.getVerticalScrollBar().setUI(new SlimScrollBarUI(SCROLL_THUMB));
    scroll.getHorizontalScrollBar().setUI(new SlimScrollBarUI(SCROLL_THUMB));
    scroll.getVerticalScrollBar().setBackground(ExplorerTheme.SURFACE);
    scroll.getHorizontalScrollBar().setBackground(ExplorerTheme.SURFACE);
    JLabel corner = new JLabel();
    corner.setOpaque(true);
    corner.setBackground(ExplorerTheme.HEADER);
    scroll.setCorner(JScrollPane.UPPER_RIGHT_CORNER, corner);
    scroll.getViewport().setBackground(ExplorerTheme.SURFACE);
    return scroll;
  }

  /**
   * Shows only whole rows of a list or table: the scroll pane takes the most rows that fit, the
   * component below it follows right under, and what is left stays empty at the bottom.
   */
  static javax.swing.JPanel wholeRows(
      JScrollPane scroll, int rowHeight, java.util.function.IntSupplier header, JComponent below) {
    javax.swing.JPanel panel =
        new javax.swing.JPanel(null) {
          @Override
          public void doLayout() {
            int belowHeight = below == null ? 0 : below.getPreferredSize().height;
            java.awt.Insets in = scroll.getInsets();
            int frame = in.top + in.bottom + header.getAsInt();
            int room = getHeight() - belowHeight - frame;
            int rows = Math.max(1, room / rowHeight);
            int height = Math.min(getHeight() - belowHeight, frame + rows * rowHeight);
            scroll.setBounds(0, 0, getWidth(), height);
            if (below != null) below.setBounds(0, height, getWidth(), belowHeight);
          }

          @Override
          public java.awt.Dimension getPreferredSize() {
            return scroll.getPreferredSize();
          }
        };
    panel.setOpaque(false);
    panel.add(scroll);
    if (below != null) panel.add(below);
    return panel;
  }

  /** A flat dark header row with a line under it. */
  static void header(JTable table) {
    DefaultTableCellRenderer head =
        new DefaultTableCellRenderer() {
          @Override
          public Component getTableCellRendererComponent(
              JTable t, Object value, boolean selected, boolean focus, int row, int column) {
            super.getTableCellRendererComponent(t, value, false, false, row, column);
            setBackground(ExplorerTheme.HEADER);
            setForeground(ExplorerTheme.MUTED);
            setFont(t.getFont().deriveFont(Font.BOLD, 12.5f));
            // a heading stands over its numbers, which are set to the right
            Class<?> kind = t.getColumnClass(column);
            boolean number =
                kind == PlayerStrengthWindow.Level.class
                    || kind == PlayerStrengthWindow.Share.class;
            setHorizontalAlignment(number ? SwingConstants.RIGHT : LEFT);
            setBorder(
                BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, ExplorerTheme.BORDER),
                    BorderFactory.createEmptyBorder(6, 10, 6, 10)));
            return this;
          }
        };
    table.getTableHeader().setDefaultRenderer(head);
    table.getTableHeader().setBackground(ExplorerTheme.HEADER);
    table.getTableHeader().setBorder(BorderFactory.createEmptyBorder());
  }
}
