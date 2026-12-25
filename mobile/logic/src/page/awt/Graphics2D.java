package page.awt;

import org.teavm.jso.JSBody;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import page.awt.font.FontRenderContext;
import page.awt.geom.AffineTransform;
import page.awt.geom.Area;
import page.awt.geom.Rectangle2D;
import page.awt.image.BufferedImage;

/** The desktop's way of drawing, on a canvas of the page. */
public class Graphics2D extends Graphics {
  /** Farther out than anything is drawn. */
  private static final double FAR = 1e5;

  /** Where the clip was when it was asked for; setting it again takes the later ones off. */
  private record Mark(int depth, Rectangle2D seen) implements Shape {
    @Override
    public void trace(Pen pen) {}
  }

  /** Where the drawing goes; asked for at the first stroke, so what draws nothing needs nothing. */
  public interface Surface {
    CanvasRenderingContext2D context();
  }

  /** Null for a hand that only goes through the motions. */
  private final Surface surface;

  private CanvasRenderingContext2D context;
  private AffineTransform transform;
  private Color color = Color.BLACK;
  private Paint paint = Color.BLACK;
  private BasicStroke stroke = new BasicStroke(1);
  private Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
  private float alpha = 1;
  private int clips;

  /** The part of the canvas that can be seen, in its own points; null when that is not known. */
  private Rectangle2D seen;

  public Graphics2D(Surface surface, double scale) {
    this(surface, AffineTransform.getScaleInstance(scale, scale));
  }

  private Graphics2D(Surface surface, AffineTransform transform) {
    this.surface = surface;
    this.transform = new AffineTransform(transform);
  }

  /** Draws nothing, for whoever only wants to know what would be where. */
  public static Graphics2D blind(int x, int y, int width, int height) {
    Graphics2D g = new Graphics2D(null, 1);
    g.seen = new Rectangle2D.Double(x, y, width, height);
    return g;
  }

  @Override
  public Graphics create() {
    Graphics2D copy = new Graphics2D(surface, transform);
    copy.color = color;
    copy.paint = paint;
    copy.stroke = stroke;
    copy.font = font;
    copy.alpha = alpha;
    copy.seen = seen;
    return copy;
  }

  @Override
  public void dispose() {
    unclip(0);
  }

  private void unclip(int depth) {
    for (; clips > depth; clips--) if (surface != null) context.restore();
  }

  @Override
  public void setColor(Color color) {
    if (color == null) return;
    this.color = color;
    paint = color;
  }

  public Color getColor() {
    return color;
  }

  public void setPaint(Paint paint) {
    if (paint instanceof Color plain) setColor(plain);
    else if (paint != null) this.paint = paint;
  }

  public void setStroke(Stroke stroke) {
    this.stroke = (BasicStroke) stroke;
  }

  public void setComposite(Composite composite) {
    alpha = ((AlphaComposite) composite).alpha;
  }

  public Composite getComposite() {
    return new AlphaComposite(alpha);
  }

  public void setFont(Font font) {
    this.font = font;
  }

  public Font getFont() {
    return font;
  }

  public FontMetrics getFontMetrics() {
    return getFontMetrics(font);
  }

  public FontMetrics getFontMetrics(Font of) {
    return new FontMetrics(of);
  }

  public FontRenderContext getFontRenderContext() {
    return new FontRenderContext(transform, true, true);
  }

  public void setRenderingHint(Object key, Object value) {}

  public Object getRenderingHint(Object key) {
    return null;
  }

  public AffineTransform getTransform() {
    return new AffineTransform(transform);
  }

  public void setTransform(AffineTransform transform) {
    this.transform = new AffineTransform(transform);
  }

  public void translate(double x, double y) {
    transform.translate(x, y);
  }

  public void translate(int x, int y) {
    transform.translate(x, y);
  }

  public void scale(double x, double y) {
    transform.scale(x, y);
  }

  public void rotate(double angle) {
    transform.rotate(angle);
  }

  public void rotate(double angle, double x, double y) {
    transform.translate(x, y);
    transform.rotate(angle);
    transform.translate(-x, -y);
  }

  // What can be seen

  public Shape getClip() {
    return new Mark(clips, seen);
  }

  public void setClip(Shape clip) {
    if (clip instanceof Mark mark) {
      unclip(mark.depth());
      seen = mark.seen();
    } else {
      unclip(0);
      seen = null;
      if (clip != null) clip(clip);
    }
  }

  public void clip(Shape shape) {
    Rectangle2D reach = shape.reach();
    if (reach != null) {
      Rectangle2D on = onCanvas(reach.getX(), reach.getY(), reach.getWidth(), reach.getHeight());
      seen = seen == null ? on : both(seen, on);
    }
    clips++;
    if (surface == null) return;
    context = surface.context();
    context.save();
    begin(shape);
    clip(context, shape.isEvenOdd() ? "evenodd" : "nonzero");
    if (shape instanceof Area area) keepOff(area);
  }

  private void keepOff(Area area) {
    for (Shape hole : area.holes()) {
      context.beginPath();
      context.rect(-FAR, -FAR, 2 * FAR, 2 * FAR);
      hole.trace(new Shape.Pen(context));
      clip(context, "evenodd");
    }
  }

  @JSBody(
      params = {"context", "rule"},
      script = "context.clip(rule);")
  private static native void clip(CanvasRenderingContext2D context, String rule);

  @JSBody(
      params = {"context", "rule"},
      script = "context.fill(rule);")
  private static native void fill(CanvasRenderingContext2D context, String rule);

  public void clipRect(int x, int y, int width, int height) {
    clip(new Rectangle(x, y, width, height));
  }

  /** The part that can be seen, or null when it is turned or not known. */
  public Rectangle getClipBounds() {
    if (seen == null || transform.getShearX() != 0 || transform.getShearY() != 0) return null;
    double left = (seen.getX() - transform.getTranslateX()) / transform.getScaleX();
    double top = (seen.getY() - transform.getTranslateY()) / transform.getScaleY();
    double right = (seen.getMaxX() - transform.getTranslateX()) / transform.getScaleX();
    double bottom = (seen.getMaxY() - transform.getTranslateY()) / transform.getScaleY();
    int x = (int) Math.floor(Math.min(left, right));
    int y = (int) Math.floor(Math.min(top, bottom));
    return new Rectangle(
        x,
        y,
        (int) Math.ceil(Math.max(left, right)) - x,
        (int) Math.ceil(Math.max(top, bottom)) - y);
  }

  private static Rectangle2D both(Rectangle2D a, Rectangle2D b) {
    double x = Math.max(a.getX(), b.getX());
    double y = Math.max(a.getY(), b.getY());
    double right = Math.min(a.getMaxX(), b.getMaxX());
    double bottom = Math.min(a.getMaxY(), b.getMaxY());
    return new Rectangle2D.Double(x, y, Math.max(0, right - x), Math.max(0, bottom - y));
  }

  /** The frame around a frame once it is turned and moved. */
  private Rectangle2D onCanvas(double x, double y, double width, double height) {
    double[] across = new double[4];
    double[] down = new double[4];
    for (int i = 0; i < 4; i++) {
      double px = x + (i % 2) * width;
      double py = y + (i / 2) * height;
      across[i] =
          px * transform.getScaleX() + py * transform.getShearX() + transform.getTranslateX();
      down[i] =
          px * transform.getShearY() + py * transform.getScaleY() + transform.getTranslateY();
    }
    double left = Math.min(Math.min(across[0], across[1]), Math.min(across[2], across[3]));
    double top = Math.min(Math.min(down[0], down[1]), Math.min(down[2], down[3]));
    double right = Math.max(Math.max(across[0], across[1]), Math.max(across[2], across[3]));
    double bottom = Math.max(Math.max(down[0], down[1]), Math.max(down[2], down[3]));
    return new Rectangle2D.Double(left, top, right - left, bottom - top);
  }

  /** Whether nothing of a frame can be seen: much of a long page is somewhere else. */
  private boolean hidden(double x, double y, double width, double height) {
    if (surface == null) return true;
    if (seen == null) return false;
    Rectangle2D on = onCanvas(x, y, width, height);
    return on.getX() > seen.getMaxX()
        || on.getMaxX() < seen.getX()
        || on.getY() > seen.getMaxY()
        || on.getMaxY() < seen.getY();
  }

  /** Whether a part of a frame can be seen, for whoever has much to do before drawing. */
  public boolean sees(double x, double y, double width, double height) {
    return !hidden(x, y, width, height);
  }

  private boolean hidden(Shape shape, double around) {
    if (surface == null) return true;
    Rectangle2D reach = shape.reach();
    return reach != null
        && hidden(
            reach.getX() - around,
            reach.getY() - around,
            reach.getWidth() + 2 * around,
            reach.getHeight() + 2 * around);
  }

  // Shapes

  public void fill(Shape shape) {
    if (hidden(shape, 1)) return;
    if (shape instanceof Area area && !area.holes().isEmpty()) {
      ready();
      context.save();
      keepOff(area);
      begin(shape);
      paint.fillWith(context);
      fill(context, "nonzero");
      context.restore();
      return;
    }
    begin(shape);
    paint.fillWith(context);
    fill(context, shape.isEvenOdd() ? "evenodd" : "nonzero");
  }

  public void draw(Shape shape) {
    if (hidden(shape, stroke.width + 1)) return;
    begin(shape);
    context.setStrokeStyle(color.css());
    context.setLineWidth(stroke.width);
    context.setLineCap(
        stroke.cap == BasicStroke.CAP_ROUND
            ? "round"
            : stroke.cap == BasicStroke.CAP_BUTT ? "butt" : "square");
    context.setLineJoin(
        stroke.join == BasicStroke.JOIN_ROUND
            ? "round"
            : stroke.join == BasicStroke.JOIN_MITER ? "miter" : "bevel");
    dash(context, stroke.dash == null ? new float[0] : stroke.dash);
    context.stroke();
  }

  @JSBody(
      params = {"context", "dash"},
      script = "context.setLineDash(Array.from(dash));")
  private static native void dash(CanvasRenderingContext2D context, float[] dash);

  private void begin(Shape shape) {
    ready();
    context.beginPath();
    shape.trace(new Shape.Pen(context));
  }

  private void ready() {
    context = surface.context();
    context.setTransform(
        transform.getScaleX(),
        transform.getShearY(),
        transform.getShearX(),
        transform.getScaleY(),
        transform.getTranslateX(),
        transform.getTranslateY());
    context.setGlobalAlpha(alpha);
  }

  public void fillRect(int x, int y, int width, int height) {
    fill(new Rectangle(x, y, width, height));
  }

  public void fillOval(int x, int y, int width, int height) {
    fill(new page.awt.geom.Ellipse2D.Double(x, y, width, height));
  }

  public void drawOval(int x, int y, int width, int height) {
    draw(new page.awt.geom.Ellipse2D.Double(x, y, width, height));
  }

  public void fillRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
    fill(new page.awt.geom.RoundRectangle2D.Double(x, y, width, height, arcWidth, arcHeight));
  }

  public void drawRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
    draw(new page.awt.geom.RoundRectangle2D.Double(x, y, width, height, arcWidth, arcHeight));
  }

  public void drawLine(int fromX, int fromY, int toX, int toY) {
    draw(new page.awt.geom.Line2D.Double(fromX, fromY, toX, toY));
  }

  // Words and pictures

  public void drawString(String text, float x, float y) {
    double size = font.getSize2D();
    // how wide it is does not matter here: hardly anything lies beside what is seen
    if (hidden(x - size, y - 1.3 * size, FAR, 1.8 * size)) return;
    ready();
    context.setFont(font.css());
    context.setTextAlign("left");
    context.setTextBaseline("alphabetic");
    context.setFillStyle(color.css());
    if (font.tracking() == 0) {
      context.fillText(text, x, y);
      return;
    }
    double at = x;
    for (int i = 0; i < text.length(); ) {
      String letter = new String(Character.toChars(text.codePointAt(i)));
      context.fillText(letter, at, y);
      at += FontMetrics.width(font, letter);
      i += letter.length();
    }
  }

  public void drawString(String text, int x, int y) {
    drawString(text, (float) x, (float) y);
  }

  public void drawImage(BufferedImage image, int x, int y, Object observer) {
    drawImage(image, x, y, image.getWidth(), image.getHeight(), observer);
  }

  public void drawImage(BufferedImage image, int x, int y, int width, int height, Object observer) {
    if (hidden(x, y, width, height)) return;
    ready();
    image.draw(context, x, y, width, height);
  }

  /** The same with a frame that lies between the points. */
  public void drawImage(BufferedImage image, double x, double y, double width, double height) {
    if (hidden(x, y, width, height)) return;
    ready();
    image.draw(context, x, y, width, height);
  }

  /** Everything drawn from now on throws a shadow; lengths are in points of the canvas. */
  public void shadow(Color colour, double across, double down, double soft) {
    ready();
    context.setShadowColor(colour.css());
    context.setShadowOffsetX(across);
    context.setShadowOffsetY(down);
    context.setShadowBlur(soft);
  }

  public void drawImage(BufferedImage image, AffineTransform where, Object observer) {
    AffineTransform before = transform;
    transform = new AffineTransform(transform);
    transform.concatenate(where);
    drawImage(image, 0, 0, observer);
    transform = before;
  }
}
