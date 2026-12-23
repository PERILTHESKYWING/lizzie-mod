package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import javax.swing.ImageIcon;

/** The arrow at the end of a scroll bar; the dark 仙境 look tones its white square down. */
final class ScrollArrowIcon extends ImageIcon {
  /** Reads {@code /assets/<name>.png}. */
  ScrollArrowIcon(String name) {
    super(ScrollArrowIcon.class.getResource("/assets/" + name + ".png"));
  }

  @Override
  public synchronized void paintIcon(Component c, Graphics g, int x, int y) {
    super.paintIcon(c, g, x, y);
    if (XianjingStyle.isOn()) {
      g.setColor(new Color(20, 18, 15, 190));
      g.fillRect(x, y, getIconWidth(), getIconHeight());
    }
  }
}
