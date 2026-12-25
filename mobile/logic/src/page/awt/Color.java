package page.awt;

import org.teavm.jso.canvas.CanvasRenderingContext2D;

/** A colour, as the desktop's code names it. */
public class Color implements Paint {
  public static final Color BLACK = new Color(0, 0, 0);
  public static final Color WHITE = new Color(255, 255, 255);

  private final int red;
  private final int green;
  private final int blue;
  private final int alpha;

  public Color(int red, int green, int blue, int alpha) {
    this.red = red;
    this.green = green;
    this.blue = blue;
    this.alpha = alpha;
  }

  public Color(int red, int green, int blue) {
    this(red, green, blue, 255);
  }

  public Color(int rgb) {
    this(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255);
  }

  public int getRed() {
    return red;
  }

  public int getGreen() {
    return green;
  }

  public int getBlue() {
    return blue;
  }

  public int getAlpha() {
    return alpha;
  }

  public int getRGB() {
    return alpha << 24 | red << 16 | green << 8 | blue;
  }

  @Override
  public void fillWith(CanvasRenderingContext2D context) {
    context.setFillStyle(css());
  }

  public String css() {
    return "rgba(" + red + "," + green + "," + blue + "," + alpha / 255.0 + ")";
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Color c
        && c.red == red
        && c.green == green
        && c.blue == blue
        && c.alpha == alpha;
  }

  @Override
  public int hashCode() {
    return alpha << 24 | red << 16 | green << 8 | blue;
  }
}
