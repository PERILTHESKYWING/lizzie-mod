package page.awt;

import java.util.HashMap;
import java.util.Map;
import org.teavm.jso.JSBody;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.canvas.TextMetrics;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;
import page.awt.geom.Rectangle2D;

public class FontMetrics {
  /** A page that is painted again asks for the same widths again. */
  private static final int REMEMBERED = 3000;

  private static final Map<String, Double> WIDTHS = new HashMap<>();
  private static CanvasRenderingContext2D ruler;

  private final Font font;

  public FontMetrics(Font font) {
    this.font = font;
  }

  /** New letters have come: what was measured with others is wrong now. */
  public static void forget() {
    WIDTHS.clear();
  }

  private static TextMetrics measure(Font font, String text) {
    if (ruler == null) {
      HTMLCanvasElement canvas = HTMLDocument.current().createElement("canvas").cast();
      ruler = (CanvasRenderingContext2D) canvas.getContext("2d");
    }
    ruler.setFont(font.css());
    return ruler.measureText(text);
  }

  static double width(Font font, String text) {
    String key = font.css() + "|" + text;
    Double known = WIDTHS.get(key);
    if (known == null) {
      if (WIDTHS.size() > REMEMBERED) WIDTHS.clear();
      known = measure(font, text).getWidth();
      WIDTHS.put(key, known);
    }
    return known + font.tracking() * text.length();
  }

  /** The room the ink takes, around the start of the line the text stands on. */
  static Rectangle2D ink(Font font, String text) {
    TextMetrics m = measure(font, text);
    double left = left(m);
    double up = up(m);
    return new Rectangle2D.Double(-left, -up, left + right(m), up + down(m));
  }

  @JSBody(params = "m", script = "return m.actualBoundingBoxLeft;")
  private static native double left(TextMetrics m);

  @JSBody(params = "m", script = "return m.actualBoundingBoxRight;")
  private static native double right(TextMetrics m);

  @JSBody(params = "m", script = "return m.actualBoundingBoxAscent;")
  private static native double up(TextMetrics m);

  @JSBody(params = "m", script = "return m.actualBoundingBoxDescent;")
  private static native double down(TextMetrics m);

  public int stringWidth(String text) {
    return (int) Math.ceil(width(font, text));
  }

  public Rectangle2D getStringBounds(String text, Graphics2D g) {
    return new Rectangle2D.Double(0, -getAscent(), width(font, text), getHeight());
  }

  public int getAscent() {
    return Math.round(font.getSize2D() * font.ascent());
  }

  public int getDescent() {
    return Math.round(font.getSize2D() * font.descent());
  }

  public int getHeight() {
    return getAscent() + getDescent();
  }
}
