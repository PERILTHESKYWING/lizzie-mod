package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;

/** Buttons a component paints itself: what it paints is what can be pressed. */
final class BossKeys {
  private record Key(Rectangle area, Runnable press) {}

  private final JComponent on;
  private final List<Key> keys = new ArrayList<>();
  private Point mouse;

  BossKeys(JComponent on) {
    this.on = on;
    MouseAdapter mice =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent event) {
            over(event.getPoint());
          }

          @Override
          public void mouseExited(MouseEvent event) {
            over(null);
          }

          @Override
          public void mousePressed(MouseEvent event) {
            press(event.getPoint());
          }
        };
    on.addMouseListener(mice);
    on.addMouseMotionListener(mice);
  }

  private void over(Point at) {
    int before = under(mouse);
    mouse = at;
    int now = under(at);
    if (before == now) return;
    on.setCursor(Cursor.getPredefinedCursor(now >= 0 ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    on.repaint();
  }

  /** The key under a point, the one painted last first; -1 for none. */
  private int under(Point at) {
    for (int i = keys.size() - 1; at != null && i >= 0; i--) {
      if (keys.get(i).area().contains(at)) return i;
    }
    return -1;
  }

  private void press(Point at) {
    int key = under(at);
    if (key >= 0) keys.get(key).press().run();
  }

  /** The component paints itself anew. */
  void begin() {
    keys.clear();
  }

  /** Makes an area press something; tells whether the mouse is over it. */
  boolean area(Rectangle area, Runnable press) {
    keys.add(new Key(area, press));
    return mouse != null && area.contains(mouse);
  }

  /** Whether an area touches one that can be pressed. */
  boolean isOn(Rectangle a) {
    return keys.stream().anyMatch(key -> key.area().intersects(a.x, a.y, a.width, a.height));
  }

  /** How wide a button with these words is. */
  static int width(Graphics2D g, String words, int size) {
    return g.getFontMetrics(StudyUi.font(words, true, size)).stringWidth(words) + 2 * size;
  }

  /**
   * A button with words.
   *
   * @param main whether it is the one that goes on
   * @return its width
   */
  int put(
      Graphics2D g,
      String words,
      int x,
      int y,
      int height,
      int size,
      boolean main,
      Runnable press) {
    int width = width(g, words, size);
    put(g, words, new Rectangle(x, y, width, height), size, main, press);
    return width;
  }

  void put(Graphics2D g, String words, Rectangle area, int size, boolean main, Runnable press) {
    boolean over = area(area, press);
    Color ground =
        main
            ? over ? XianjingStyle.PAPER : XianjingStyle.BRASS
            : over ? XianjingStyle.SELECTED : XianjingStyle.LACQUER_RAISED;
    g.setColor(ground);
    g.fill(new RoundRectangle2D.Double(area.x, area.y, area.width, area.height, 14, 14));
    g.setFont(StudyUi.font(words, true, size));
    g.setColor(main ? XianjingStyle.LACQUER : XianjingStyle.PAPER);
    g.drawString(
        words,
        (float) (area.x + (area.width - g.getFontMetrics().stringWidth(words)) / 2.0),
        StudyUi.baseline(g.getFontMetrics(), area.y + area.height / 2f));
  }
}
