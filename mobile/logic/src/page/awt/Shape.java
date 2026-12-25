package page.awt;

import org.teavm.jso.JSBody;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import page.awt.geom.Point2D;
import page.awt.geom.Rectangle2D;

/** A shape draws its own outline into the path of a canvas. */
public interface Shape {
  void trace(Pen pen);

  /** Whether overlapping parts are holes. */
  default boolean isEvenOdd() {
    return false;
  }

  /** Whether a point is in it; only those with a frame know. */
  default boolean contains(double x, double y) {
    return false;
  }

  default boolean contains(Point2D point) {
    return contains(point.getX(), point.getY());
  }

  /** A frame it all lies in, or null when it does not know one. */
  default Rectangle2D reach() {
    return null;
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

    /** Angles in degrees from three o'clock against the clock, as Java counts them. */
    public void arc(
        double x, double y, double across, double down, double start, double extent) {
      double from = -Math.toRadians(start);
      double to = -Math.toRadians(start + extent);
      context.moveTo(x + across * Math.cos(from), y + down * Math.sin(from));
      ellipse(context, x, y, across, down, from, to, extent > 0);
    }

    @JSBody(
        params = {"context", "x", "y", "across", "down", "from", "to", "back"},
        script = "context.ellipse(x, y, across, down, 0, from, to, back);")
    private static native void ellipse(
        CanvasRenderingContext2D context,
        double x,
        double y,
        double across,
        double down,
        double from,
        double to,
        boolean back);

    public void circle(double x, double y, double radius) {
      context.moveTo(x + radius, y);
      context.arc(x, y, radius, 0, 2 * Math.PI);
    }
  }
}
