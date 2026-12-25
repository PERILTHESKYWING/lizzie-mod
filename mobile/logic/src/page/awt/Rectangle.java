package page.awt;

import page.awt.geom.Rectangle2D;

public class Rectangle extends Rectangle2D {
  public int x;
  public int y;
  public int width;
  public int height;

  public Rectangle(int x, int y, int width, int height) {
    this.x = x;
    this.y = y;
    this.width = width;
    this.height = height;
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
  public double getWidth() {
    return width;
  }

  @Override
  public double getHeight() {
    return height;
  }

  public boolean contains(int px, int py) {
    return contains((double) px, (double) py);
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Rectangle r
        && r.x == x
        && r.y == y
        && r.width == width
        && r.height == height;
  }

  @Override
  public int hashCode() {
    return ((x * 31 + y) * 31 + width) * 31 + height;
  }
}
