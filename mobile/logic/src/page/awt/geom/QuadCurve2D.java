package page.awt.geom;

import page.awt.Shape;

public abstract class QuadCurve2D implements Shape {
  public static class Double extends QuadCurve2D {
    private final double[] points;

    public Double(
        double fromX, double fromY, double overX, double overY, double toX, double toY) {
      points = new double[] {fromX, fromY, overX, overY, toX, toY};
    }

    @Override
    public void trace(Pen pen) {
      pen.moveTo(points[0], points[1]);
      pen.quadTo(points[2], points[3], points[4], points[5]);
    }
  }
}
