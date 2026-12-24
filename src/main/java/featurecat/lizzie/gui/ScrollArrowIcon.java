package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;

/**
 * The arrow at the end of a scroll bar: the app's own small picture (dark on white), or a paper
 * arrow on the dark track while the 仙境 look is on.
 */
final class ScrollArrowIcon extends ImageIcon {
  private final String name;

  private ScrollArrowIcon(String name) {
    super(ScrollArrowIcon.class.getResource("/assets/" + name + ".png"));
    this.name = name;
  }

  /** A scroll bar button with the picture {@code /assets/<name>.png}. */
  static JButton button(String name) {
    return new JButton(new ScrollArrowIcon(name)) {
      @Override
      public Icon getDisabledIcon() {
        return XianjingStyle.isOn() ? getIcon() : super.getDisabledIcon();
      }
    };
  }

  @Override
  public synchronized void paintIcon(Component c, Graphics g, int x, int y) {
    if (!XianjingStyle.isOn()) {
      super.paintIcon(c, g, x, y);
      return;
    }
    Graphics2D g2 = (Graphics2D) g.create();
    try {
      g2.setColor(XianjingStyle.TRACK);
      g2.fillRect(0, 0, c.getWidth(), c.getHeight());
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g2.setColor(c.isEnabled() ? XianjingStyle.PAPER_SOFT : new Color(92, 108, 97));
      g2.translate(c.getWidth() / 2.0, c.getHeight() / 2.0);
      g2.rotate(
          switch (name) {
            case "smallRight" -> Math.PI / 2;
            case "smallDown" -> Math.PI;
            case "smallLeft" -> -Math.PI / 2;
            default -> 0;
          });
      g2.fill(new Polygon(new int[] {-3, 3, 0}, new int[] {2, 2, -2}, 3));
    } finally {
      g2.dispose();
    }
  }
}
