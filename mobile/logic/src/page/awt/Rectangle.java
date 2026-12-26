package page.awt;

public class Rectangle implements Shape {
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

  public boolean contains(int px, int py) {
    return px >= x && py >= y && px < x + width && py < y + height;
  }

  @Override
  public void trace(Pen pen) {
    pen.rect(x, y, width, height);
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
