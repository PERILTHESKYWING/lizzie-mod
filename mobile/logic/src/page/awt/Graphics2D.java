package page.awt;

import org.teavm.jso.JSBody;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import page.awt.geom.AffineTransform;
import page.awt.image.BufferedImage;

/** The desktop's way of drawing, on a canvas of the page. */
public class Graphics2D extends Graphics {
  /** Where the clip was when it was asked for; setting it again takes the later ones off. */
  private record Mark(int depth) implements Shape {
    @Override
    public void trace(Pen pen) {}
  }

  /** Where the drawing goes; asked for at the first stroke, so what draws nothing needs nothing. */
  public interface Surface {
    CanvasRenderingContext2D context();
  }

  private final Surface surface;
  private CanvasRenderingContext2D context;
  private AffineTransform transform;
  private Color color = Color.BLACK;
  private BasicStroke stroke = new BasicStroke(1);
  private Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
  private float alpha = 1;
  private int clips;

  public Graphics2D(Surface surface, double scale) {
    this(surface, AffineTransform.getScaleInstance(scale, scale));
  }

  private Graphics2D(Surface surface, AffineTransform transform) {
    this.surface = surface;
    this.transform = new AffineTransform(transform);
  }

  @Override
  public Graphics create() {
    Graphics2D copy = new Graphics2D(surface, transform);
    copy.color = color;
    copy.stroke = stroke;
    copy.font = font;
    copy.alpha = alpha;
    return copy;
  }

  @Override
  public void dispose() {
    for (; clips > 0; clips--) context.restore();
  }

  @Override
  public void setColor(Color color) {
    if (color != null) this.color = color;
  }

  public Color getColor() {
    return color;
  }

  public void setStroke(Stroke stroke) {
    this.stroke = (BasicStroke) stroke;
  }

  public void setComposite(Composite composite) {
    alpha = ((AlphaComposite) composite).alpha;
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

  public void setRenderingHint(Object key, Object value) {}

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

  public Shape getClip() {
    return new Mark(clips);
  }

  public void setClip(Shape clip) {
    int depth = clip instanceof Mark mark ? mark.depth() : 0;
    for (; clips > depth; clips--) context.restore();
    if (clip != null && !(clip instanceof Mark)) clip(clip);
  }

  public void clip(Shape shape) {
    context = surface.context();
    context.save();
    clips++;
    begin(shape);
    clip(context, shape.isEvenOdd() ? "evenodd" : "nonzero");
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

  public void fill(Shape shape) {
    begin(shape);
    context.setFillStyle(color.css());
    fill(context, shape.isEvenOdd() ? "evenodd" : "nonzero");
  }

  public void draw(Shape shape) {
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

  public void drawString(String text, float x, float y) {
    ready();
    context.setFont(font.css());
    context.setTextAlign("left");
    context.setTextBaseline("alphabetic");
    context.setFillStyle(color.css());
    context.fillText(text, x, y);
  }

  public void drawString(String text, int x, int y) {
    drawString(text, (float) x, (float) y);
  }

  public void drawImage(BufferedImage image, int x, int y, Object observer) {
    ready();
    context.drawImage(image.source(), x, y);
  }

  public void drawImage(BufferedImage image, int x, int y, int width, int height, Object observer) {
    ready();
    context.drawImage(image.source(), x, y, width, height);
  }
}
