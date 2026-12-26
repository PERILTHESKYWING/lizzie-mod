package page.awt;

import page.awt.geom.Point2D;

public class Point extends Point2D {
  public int x;
  public int y;

  public Point(int x, int y) {
    this.x = x;
    this.y = y;
  }

  @Override
  public double getX() {
    return x;
  }

  @Override
  public double getY() {
    return y;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Point p && p.x == x && p.y == y;
  }

  @Override
  public int hashCode() {
    return x * 31 + y;
  }
}
