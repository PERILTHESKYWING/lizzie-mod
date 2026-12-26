package page.awt.image;

import org.teavm.jso.canvas.CanvasImageSource;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.typedarrays.Uint8ClampedArray;
import page.awt.Graphics2D;

/** A picture as a canvas of the page. */
public class BufferedImage {
  public static final int TYPE_INT_RGB = 1;
  public static final int TYPE_INT_ARGB = 2;

  private final HTMLCanvasElement canvas;

  public BufferedImage(HTMLCanvasElement canvas) {
    this.canvas = canvas;
  }

  public BufferedImage(int width, int height, int type) {
    this(HTMLDocument.current().createElement("canvas").<HTMLCanvasElement>cast());
    canvas.setWidth(width);
    canvas.setHeight(height);
  }

  public int getWidth() {
    return canvas.getWidth();
  }

  public int getHeight() {
    return canvas.getHeight();
  }

  public Graphics2D createGraphics() {
    return new Graphics2D(this::context, 1);
  }

  private CanvasRenderingContext2D context() {
    return (CanvasRenderingContext2D) canvas.getContext("2d");
  }

  /** The colours of a part of the picture, without how clear they are. */
  public int[] getRGB(int x, int y, int width, int height, int[] into, int from, int row) {
    int[] rgb = into == null ? new int[from + row * height] : into;
    Uint8ClampedArray bytes = context().getImageData(x, y, width, height).getData();
    for (int i = 0; i < width * height; i++) {
      rgb[from + i / width * row + i % width] =
          bytes.get(4 * i) << 16 | bytes.get(4 * i + 1) << 8 | bytes.get(4 * i + 2);
    }
    return rgb;
  }

  public CanvasImageSource source() {
    return canvas;
  }
}
