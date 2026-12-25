package page.awt.geom;

/** A part of the outline of an ellipse; only the open kind is drawn anywhere. */
public abstract class Arc2D extends RectangularShape {
  public static final int OPEN = 0;

  public static class Double extends Arc2D {
    private final double x;
    private final double y;
    private final double width;
    private final double height;
    private final double start;
    private final double extent;

    /**
     * @param start where it begins, in degrees from three o'clock against the clock
     * @param extent how far it goes from there, negative with the clock
     */
    public Double(
        double x, double y, double width, double height, double start, double extent, int type) {
      this.x = x;
      this.y = y;
      this.width = width;
      this.height = height;
      this.start = start;
      this.extent = extent;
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
      pen.arc(x + width / 2, y + height / 2, width / 2, height / 2, start, extent);
    }
  }
}
