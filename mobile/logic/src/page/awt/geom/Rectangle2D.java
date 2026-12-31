package page.awt.geom;

public abstract class Rectangle2D extends RectangularShape {
  @Override
  public Rectangle2D reach() {
    return this;
  }

  @Override
  public void trace(Pen pen) {
    pen.rect(getX(), getY(), getWidth(), getHeight());
  }

  public boolean intersects(double x, double y, double width, double height) {
    return x < getX() + getWidth()
        && y < getY() + getHeight()
        && x + width > getX()
        && y + height > getY();
  }

  public boolean contains(Rectangle2D other) {
    return other.getX() >= getX()
        && other.getY() >= getY()
        && other.getMaxX() <= getMaxX()
        && other.getMaxY() <= getMaxY();
  }

  public static class Double extends Rectangle2D {
    public double x;
    public double y;
    public double width;
    public double height;

    public Double(double x, double y, double width, double height) {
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
  }
}
