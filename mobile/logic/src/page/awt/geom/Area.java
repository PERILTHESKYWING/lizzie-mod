package page.awt.geom;

import java.util.ArrayList;
import java.util.List;
import page.awt.Shape;

/** A shape without some others; the drawing keeps off those. */
public class Area implements Shape {
  private final Shape whole;
  private final List<Shape> holes = new ArrayList<>();

  public Area(Shape shape) {
    whole = shape instanceof Area area ? area.whole : shape;
    if (shape instanceof Area area) holes.addAll(area.holes);
  }

  public void subtract(Area hole) {
    holes.add(hole.whole);
  }

  /** What has been taken away. */
  public List<Shape> holes() {
    return holes;
  }

  @Override
  public void trace(Pen pen) {
    whole.trace(pen);
  }

  @Override
  public boolean isEvenOdd() {
    return whole.isEvenOdd();
  }

  @Override
  public Rectangle2D reach() {
    return whole.reach();
  }
}
