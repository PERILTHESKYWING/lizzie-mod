package page.awt.geom;

public abstract class Point2D {
  public abstract double getX();

  public abstract double getY();

  public static class Double extends Point2D {
    public double x;
    public double y;

    public Double(double x, double y) {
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
  }
}
