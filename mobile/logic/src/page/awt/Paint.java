package page.awt;

import org.teavm.jso.canvas.CanvasRenderingContext2D;

/** What a shape is filled with. */
public interface Paint {
  void fillWith(CanvasRenderingContext2D context);
}
