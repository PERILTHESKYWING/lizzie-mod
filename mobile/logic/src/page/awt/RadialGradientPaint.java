package page.awt;

import org.teavm.jso.canvas.CanvasGradient;
import org.teavm.jso.canvas.CanvasRenderingContext2D;

public class RadialGradientPaint implements Paint {
  private final float x;
  private final float y;
  private final float radius;
  private final float[] at;
  private final Color[] colours;

  public RadialGradientPaint(float x, float y, float radius, float[] at, Color[] colours) {
    this.x = x;
    this.y = y;
    this.radius = radius;
    this.at = at;
    this.colours = colours;
  }

  @Override
  public void fillWith(CanvasRenderingContext2D context) {
    CanvasGradient gradient = context.createRadialGradient(x, y, 0, x, y, radius);
    for (int i = 0; i < at.length; i++) gradient.addColorStop(at[i], colours[i].css());
    context.setFillStyle(gradient);
  }
}
