package page.awt;

import org.teavm.jso.canvas.CanvasRenderingContext2D;

/** A shape draws its own outline into the path of a canvas. */
public interface Shape {
  void trace(Pen pen);

  /** Whether overlapping parts are holes. */
  default boolean isEvenOdd() {
    return false;
  }

  /** The path of a canvas. */
  final class Pen {
    private final CanvasRenderingContext2D context;

    Pen(CanvasRenderingContext2D context) {
      this.context = context;
    }

    public void moveTo(double x, double y) {
      context.moveTo(x, y);
    }

    public void lineTo(double x, double y) {
      context.lineTo(x, y);
    }

    public void quadTo(double cx, double cy, double x, double y) {
      context.quadraticCurveTo(cx, cy, x, y);
    }

    public void curveTo(double ax, double ay, double bx, double by, double x, double y) {
      context.bezierCurveTo(ax, ay, bx, by, x, y);
    }

    public void close() {
      context.closePath();
    }

    public void rect(double x, double y, double width, double height) {
      context.rect(x, y, width, height);
    }

    public void circle(double x, double y, double radius) {
      context.moveTo(x + radius, y);
      context.arc(x, y, radius, 0, 2 * Math.PI);
    }
  }
}
