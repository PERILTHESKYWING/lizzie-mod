package page.awt.geom;

import page.awt.Shape;

public abstract class Ellipse2D implements Shape {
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
    public void trace(Pen pen) {
      pen.circle(x + width / 2, y + height / 2, Math.max(0, (width + height) / 4));
    }
  }

  public static class Float extends Double {
    public Float(float x, float y, float width, float height) {
      super(x, y, width, height);
    }
  }
}
