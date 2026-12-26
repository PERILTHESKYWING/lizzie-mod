package page.awt.geom;

public abstract class RoundRectangle2D extends RectangularShape {
  public static class Double extends RoundRectangle2D {
    private final double x;
    private final double y;
    private final double width;
    private final double height;
    private final double across;
    private final double down;

    public Double(
        double x, double y, double width, double height, double arcWidth, double arcHeight) {
      this.x = x;
      this.y = y;
      this.width = width;
      this.height = height;
      across = Math.min(arcWidth, width) / 2;
      down = Math.min(arcHeight, height) / 2;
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
    public void trace(Pen pen) {
      double right = x + width;
      double bottom = y + height;
      double k = 0.4477; // from the corner to the control point, of a quarter circle
      pen.moveTo(x + across, y);
      pen.lineTo(right - across, y);
      pen.curveTo(right - across * k, y, right, y + down * k, right, y + down);
      pen.lineTo(right, bottom - down);
      pen.curveTo(right, bottom - down * k, right - across * k, bottom, right - across, bottom);
      pen.lineTo(x + across, bottom);
      pen.curveTo(x + across * k, bottom, x, bottom - down * k, x, bottom - down);
      pen.lineTo(x, y + down);
      pen.curveTo(x, y + down * k, x + across * k, y, x + across, y);
      pen.close();
    }
  }
}
