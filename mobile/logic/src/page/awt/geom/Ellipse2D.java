package page.awt.geom;

public abstract class Ellipse2D extends RectangularShape {
  public static class Double extends Ellipse2D {
    private final double x;
    private final double y;
    private final double width;
    private final double height;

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

    @Override
    public boolean contains(double px, double py) {
      double across = (px - getCenterX()) / width;
      double down = (py - getCenterY()) / height;
      return across * across + down * down < 0.25;
    }

    @Override
    public void trace(Pen pen) {
      double across = Math.max(0, width / 2);
      double down = Math.max(0, height / 2);
      if (Math.abs(across - down) < 0.02) pen.circle(x + across, y + down, across);
      else pen.arc(x + across, y + down, across, down, 0, 360);
    }
  }

  public static class Float extends Double {
    public Float(float x, float y, float width, float height) {
      super(x, y, width, height);
    }
  }
}
