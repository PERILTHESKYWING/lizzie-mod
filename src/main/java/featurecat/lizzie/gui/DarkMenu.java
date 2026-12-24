package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.plaf.basic.BasicCheckBoxMenuItemUI;
import javax.swing.plaf.basic.BasicMenuItemUI;
import javax.swing.plaf.basic.BasicSeparatorUI;

/**
 * Menus of the explorer and the player strength window in the explorer's dark colours, whatever the
 * look and feel (its own menus are light boxes over the dark window).
 */
final class DarkMenu {
  private DarkMenu() {}

  /** Styles the menu and everything in it; call it once the items are added. */
  static JPopupMenu style(JPopupMenu menu) {
    menu.setOpaque(true);
    menu.setBackground(ExplorerTheme.HEADER);
    menu.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(ExplorerTheme.BORDER),
            BorderFactory.createEmptyBorder(4, 0, 4, 0)));
    for (Component c : menu.getComponents()) {
      if (c instanceof JMenuItem item) item(item);
      else if (c instanceof JSeparator line) line.setUI(new LineUI());
    }
    return menu;
  }

  private static void item(JMenuItem item) {
    if (item instanceof JCheckBoxMenuItem) item.setUI(new TickUI());
    else item.setUI(new ItemUI());
    item.setOpaque(true);
    item.setBackground(ExplorerTheme.HEADER);
    item.setForeground(ExplorerTheme.TEXT);
    item.setFont(item.getFont().deriveFont(Font.PLAIN, 13f));
    item.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 18));
  }

  private static void text(Graphics g, JMenuItem item, Rectangle at, String text) {
    Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.setColor(item.isEnabled() ? item.getForeground() : ExplorerTheme.MUTED.darker());
    g2.setFont(item.getFont());
    g2.drawString(text, at.x, at.y + g2.getFontMetrics().getAscent());
    g2.dispose();
  }

  private static final class ItemUI extends BasicMenuItemUI {
    @Override
    protected void installDefaults() {
      super.installDefaults();
      selectionBackground = ExplorerTheme.TRACK;
      selectionForeground = ExplorerTheme.TEXT;
      // the same room at the left as the ticks take
      checkIcon = new Tick();
    }

    @Override
    protected void paintText(Graphics g, JMenuItem item, Rectangle at, String text) {
      DarkMenu.text(g, item, at, text);
    }
  }

  private static final class TickUI extends BasicCheckBoxMenuItemUI {
    @Override
    protected void installDefaults() {
      super.installDefaults();
      selectionBackground = ExplorerTheme.TRACK;
      selectionForeground = ExplorerTheme.TEXT;
      checkIcon = new Tick();
    }

    @Override
    protected void paintText(Graphics g, JMenuItem item, Rectangle at, String text) {
      DarkMenu.text(g, item, at, text);
    }
  }

  private static final class LineUI extends BasicSeparatorUI {
    @Override
    public void paint(Graphics g, JComponent c) {
      g.setColor(ExplorerTheme.HEADER);
      g.fillRect(0, 0, c.getWidth(), c.getHeight());
      g.setColor(ExplorerTheme.TRACK);
      g.fillRect(8, c.getHeight() / 2, c.getWidth() - 16, 1);
    }

    @Override
    public Dimension getPreferredSize(JComponent c) {
      return new Dimension(0, 9);
    }
  }

  /** A plain tick for what is on, nothing for what is off. */
  private static final class Tick implements Icon {
    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
      if (!(c instanceof AbstractButton b) || !b.isSelected()) return;
      Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g2.setColor(Color.WHITE);
      g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g2.drawPolyline(new int[] {x + 2, x + 5, x + 11}, new int[] {y + 6, y + 9, y + 2}, 3);
      g2.dispose();
    }

    @Override
    public int getIconWidth() {
      return 13;
    }

    @Override
    public int getIconHeight() {
      return 12;
    }
  }
}
