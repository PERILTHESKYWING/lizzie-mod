package page.awt.geom;

import java.util.ArrayList;
import java.util.List;
import page.awt.Shape;

/** A shape with holes; the holes lie inside it and apart from each other. */
public class Area implements Shape {
  private final List<Shape> parts = new ArrayList<>();

  public Area(Shape shape) {
    parts.add(shape);
  }

  public void subtract(Area hole) {
    parts.addAll(hole.parts);
  }

  @Override
  public void trace(Pen pen) {
    for (Shape part : parts) part.trace(pen);
  }

  @Override
  public boolean isEvenOdd() {
    return true;
  }
}
