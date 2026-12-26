package page.awt;

import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;

public class FontMetrics {
  private static CanvasRenderingContext2D ruler;

  private final Font font;

  public FontMetrics(Font font) {
    this.font = font;
  }

  static double width(Font font, String text) {
    if (ruler == null) {
      HTMLCanvasElement canvas = HTMLDocument.current().createElement("canvas").cast();
      ruler = (CanvasRenderingContext2D) canvas.getContext("2d");
    }
    ruler.setFont(font.css());
    return ruler.measureText(text).getWidth();
  }

  public int stringWidth(String text) {
    return (int) Math.ceil(width(font, text));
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
