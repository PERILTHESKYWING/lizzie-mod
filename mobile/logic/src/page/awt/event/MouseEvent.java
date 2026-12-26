package page.awt.event;

import page.awt.Component;
import page.awt.Point;

public class MouseEvent {
  public static final int BUTTON1 = 1;
  public static final int BUTTON3 = 3;

  private final Component source;
  private final int x;
  private final int y;

  public MouseEvent(Component source, int x, int y) {
    this.source = source;
    this.x = x;
    this.y = y;
  }

  public Component getComponent() {
    return source;
  }

  public int getButton() {
    return BUTTON1;
  }

  public int getClickCount() {
    return 1;
  }

  public int getX() {
    return x;
  }

  public int getY() {
    return y;
  }

  public Point getPoint() {
    return new Point(x, y);
  }
}
