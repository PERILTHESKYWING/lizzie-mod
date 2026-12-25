package page.awt.image;

import org.teavm.jso.canvas.CanvasImageSource;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.canvas.ImageData;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.typedarrays.Uint8ClampedArray;
import page.awt.Graphics2D;

/** A picture as a canvas of the page, one the page has loaded, or a part of either. */
public class BufferedImage {
  public static final int TYPE_INT_RGB = 1;
  public static final int TYPE_INT_ARGB = 2;
  public static final int TYPE_INT_ARGB_PRE = 3;

  private final CanvasImageSource source;
  private final HTMLCanvasElement canvas;
  private final int left;
  private final int top;
  private final int width;
  private final int height;
  private final boolean multiplied;

  /** Points set one by one, until somebody looks at the picture. */
  private ImageData fresh;

  public BufferedImage(HTMLCanvasElement canvas) {
    this(canvas, canvas, 0, 0, canvas.getWidth(), canvas.getHeight(), false);
  }

  /** A picture the page has loaded. */
  public BufferedImage(CanvasImageSource picture, int width, int height) {
    this(picture, null, 0, 0, width, height, false);
  }

  public BufferedImage(int width, int height, int type) {
    this(sheet(width, height), type == TYPE_INT_ARGB_PRE);
  }

  private BufferedImage(HTMLCanvasElement canvas, boolean multiplied) {
    this(canvas, canvas, 0, 0, canvas.getWidth(), canvas.getHeight(), multiplied);
  }

  private BufferedImage(
      CanvasImageSource source,
      HTMLCanvasElement canvas,
      int left,
      int top,
      int width,
      int height,
      boolean multiplied) {
    this.source = source;
    this.canvas = canvas;
    this.left = left;
    this.top = top;
    this.width = width;
    this.height = height;
    this.multiplied = multiplied;
  }

  private static HTMLCanvasElement sheet(int width, int height) {
    HTMLCanvasElement canvas = HTMLDocument.current().createElement("canvas").cast();
    canvas.setWidth(width);
    canvas.setHeight(height);
    return canvas;
  }

  public int getWidth() {
    return width;
  }

  public int getHeight() {
    return height;
  }

  public BufferedImage getSubimage(int x, int y, int width, int height) {
    settle();
    return new BufferedImage(source, canvas, left + x, top + y, width, height, multiplied);
  }

  public Graphics2D createGraphics() {
    return new Graphics2D(this::context, 1);
  }

  private CanvasRenderingContext2D context() {
    settle();
    return (CanvasRenderingContext2D) canvas.getContext("2d");
  }

  /** The colours of a part of the picture, with how clear they are in the upper bits. */
  public int[] getRGB(int x, int y, int width, int height, int[] into, int from, int row) {
    int[] rgb = into == null ? new int[from + row * height] : into;
    Uint8ClampedArray bytes =
        context().getImageData(left + x, top + y, width, height).getData();
    for (int i = 0; i < width * height; i++) {
      rgb[from + i / width * row + i % width] =
          bytes.get(4 * i + 3) << 24
              | bytes.get(4 * i) << 16
              | bytes.get(4 * i + 1) << 8
              | bytes.get(4 * i + 2);
    }
    return rgb;
  }

  public WritableRaster getRaster() {
    return new WritableRaster(this);
  }

  void set(int x, int y, int argb) {
    if (fresh == null) fresh = context().getImageData(0, 0, width, height);
    Uint8ClampedArray bytes = fresh.getData();
    int at = 4 * (y * width + x);
    int alpha = argb >>> 24;
    int red = argb >> 16 & 255;
    int green = argb >> 8 & 255;
    int blue = argb & 255;
    if (multiplied && alpha > 0) {
      red = red * 255 / alpha;
      green = green * 255 / alpha;
      blue = blue * 255 / alpha;
    }
    bytes.set(at, red);
    bytes.set(at + 1, green);
    bytes.set(at + 2, blue);
    bytes.set(at + 3, alpha);
  }

  private void settle() {
    if (fresh == null) return;
    ImageData points = fresh;
    fresh = null;
    ((CanvasRenderingContext2D) canvas.getContext("2d")).putImageData(points, 0, 0);
  }

  /** Puts the picture, or its part, into a frame on a canvas. */
  public void draw(CanvasRenderingContext2D on, double x, double y, double width, double height) {
    settle();
    on.drawImage(source, left, top, this.width, this.height, x, y, width, height);
  }

  /** The whole picture as the page has it. */
  public CanvasImageSource source() {
    settle();
    return source;
  }
}
