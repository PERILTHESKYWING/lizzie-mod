package page.awt.geom;

import page.awt.Shape;

public abstract class Line2D implements Shape {
  public static class Double extends Line2D {
    private final double fromX;
    private final double fromY;
    private final double toX;
    private final double toY;

    public Double(double fromX, double fromY, double toX, double toY) {
      this.fromX = fromX;
      this.fromY = fromY;
      this.toX = toX;
      this.toY = toY;
    }

    @Override
    public void trace(Pen pen) {
      pen.moveTo(fromX, fromY);
      pen.lineTo(toX, toY);
    }
  }
}
