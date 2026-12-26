package page.awt.event;

import page.awt.Component;

public class MouseWheelEvent extends MouseEvent {
  private final int rotation;

  public MouseWheelEvent(Component source, int x, int y, int rotation) {
    super(source, x, y);
    this.rotation = rotation;
  }

  public int getWheelRotation() {
    return rotation;
  }
}
