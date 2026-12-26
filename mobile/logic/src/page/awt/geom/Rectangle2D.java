package page.awt.geom;

import page.awt.Shape;

public abstract class Rectangle2D implements Shape {
  public abstract double getWidth();

  public abstract double getHeight();

  public static class Double extends Rectangle2D {
    public final double x;
    public final double y;
    public final double width;
    public final double height;

    public Double(double x, double y, double width, double height) {
      this.x = x;
      this.y = y;
      this.width = width;
      this.height = height;
    }

    public double getX() {
      return x;
    }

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

    @Override
    public void trace(Pen pen) {
      pen.rect(x, y, width, height);
    }
  }
}
