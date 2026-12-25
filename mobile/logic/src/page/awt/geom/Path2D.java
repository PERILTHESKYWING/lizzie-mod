package page.awt.geom;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import page.awt.Shape;

public abstract class Path2D implements Shape {
  public static final int WIND_EVEN_ODD = 0;
  public static final int WIND_NON_ZERO = 1;

  private final List<Consumer<Pen>> steps = new ArrayList<>();
  private final boolean evenOdd;

  private Path2D(int rule) {
    evenOdd = rule == WIND_EVEN_ODD;
  }

  public static class Double extends Path2D {
    public Double() {
      this(WIND_NON_ZERO);
    }

    public Double(int rule) {
      super(rule);
    }
  }

  public static class Float extends Path2D {
    public Float() {
      super(WIND_NON_ZERO);
    }
  }

  public void moveTo(double x, double y) {
    steps.add(pen -> pen.moveTo(x, y));
  }

  public void lineTo(double x, double y) {
    steps.add(pen -> pen.lineTo(x, y));
  }

  public void quadTo(double cx, double cy, double x, double y) {
    steps.add(pen -> pen.quadTo(cx, cy, x, y));
  }

  public void curveTo(double ax, double ay, double bx, double by, double x, double y) {
    steps.add(pen -> pen.curveTo(ax, ay, bx, by, x, y));
  }

  public void closePath() {
    steps.add(Pen::close);
  }

  @Override
  public void trace(Pen pen) {
    for (Consumer<Pen> step : steps) step.accept(pen);
  }

  @Override
  public boolean isEvenOdd() {
    return evenOdd;
  }
}
