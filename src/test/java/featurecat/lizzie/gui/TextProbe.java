package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Image;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ImageObserver;
import java.awt.image.RenderedImage;
import java.awt.image.renderable.RenderableImage;
import java.text.AttributedCharacterIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A drawing surface that draws nothing and remembers where every text went, so that a test can say
 * which texts of a page touch each other or leave it.
 */
final class TextProbe extends Graphics2D {
  /** A text and the room its capitals take. */
  record Text(String words, Rectangle2D area) {}

  final List<Text> texts;
  private final Graphics2D state;

  TextProbe() {
    this(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB).createGraphics(), new ArrayList<>());
  }

  private TextProbe(Graphics2D state, List<Text> texts) {
    this.state = state;
    this.texts = texts;
  }

  /** Every pair of texts that lie on each other. */
  List<String> clashes() {
    List<String> found = new ArrayList<>();
    for (int i = 0; i < texts.size(); i++) {
      for (int j = 0; j < i; j++) {
        if (texts.get(i).area.intersects(texts.get(j).area)) {
          found.add(texts.get(j).words + " | " + texts.get(i).words);
        }
      }
    }
    return found;
  }

  @Override
  public void drawString(String s, float x, float y) {
    if (s.isBlank()) return;
    Font font = state.getFont();
    // blanks at the end leave no ink
    String ink = s.stripTrailing();
    double w = font.getStringBounds(ink, state.getFontRenderContext()).getWidth();
    double h = font.getSize2D() * 0.72;
    Rectangle2D area = new Rectangle2D.Double(x, y - h, w, h);
    texts.add(new Text(s, state.getTransform().createTransformedShape(area).getBounds2D()));
  }

  @Override
  public Graphics create() {
    return new TextProbe((Graphics2D) state.create(), texts);
  }

  @Override
  public void setComposite(Composite a) {
    state.setComposite(a);
  }

  @Override
  public void setPaint(Paint a) {
    state.setPaint(a);
  }

  @Override
  public void setStroke(Stroke a) {
    state.setStroke(a);
  }

  @Override
  public void setRenderingHint(RenderingHints.Key a, Object b) {
    state.setRenderingHint(a, b);
  }

  @Override
  public Object getRenderingHint(RenderingHints.Key a) {
    return state.getRenderingHint(a);
  }

  @Override
  public void setRenderingHints(Map<?, ?> a) {
    state.setRenderingHints(a);
  }

  @Override
  public void addRenderingHints(Map<?, ?> a) {
    state.addRenderingHints(a);
  }

  @Override
  public RenderingHints getRenderingHints() {
    return state.getRenderingHints();
  }

  @Override
  public void translate(int a, int b) {
    state.translate(a, b);
  }

  @Override
  public void translate(double a, double b) {
    state.translate(a, b);
  }

  @Override
  public void rotate(double a) {
    state.rotate(a);
  }

  @Override
  public void rotate(double a, double b, double c) {
    state.rotate(a, b, c);
  }

  @Override
  public void scale(double a, double b) {
    state.scale(a, b);
  }

  @Override
  public void shear(double a, double b) {
    state.shear(a, b);
  }

  @Override
  public void transform(AffineTransform a) {
    state.transform(a);
  }

  @Override
  public void setTransform(AffineTransform a) {
    state.setTransform(a);
  }

  @Override
  public AffineTransform getTransform() {
    return state.getTransform();
  }

  @Override
  public Paint getPaint() {
    return state.getPaint();
  }

  @Override
  public Composite getComposite() {
    return state.getComposite();
  }

  @Override
  public void setBackground(Color a) {
    state.setBackground(a);
  }

  @Override
  public Color getBackground() {
    return state.getBackground();
  }

  @Override
  public Stroke getStroke() {
    return state.getStroke();
  }

  @Override
  public void clip(Shape a) {
    state.clip(a);
  }

  @Override
  public FontRenderContext getFontRenderContext() {
    return state.getFontRenderContext();
  }

  @Override
  public GraphicsConfiguration getDeviceConfiguration() {
    return state.getDeviceConfiguration();
  }

  @Override
  public boolean hit(Rectangle a, Shape b, boolean c) {
    return state.hit(a, b, c);
  }

  @Override
  public Color getColor() {
    return state.getColor();
  }

  @Override
  public void setColor(Color a) {
    state.setColor(a);
  }

  @Override
  public void setPaintMode() {
    state.setPaintMode();
  }

  @Override
  public void setXORMode(Color a) {
    state.setXORMode(a);
  }

  @Override
  public Font getFont() {
    return state.getFont();
  }

  @Override
  public void setFont(Font a) {
    state.setFont(a);
  }

  @Override
  public FontMetrics getFontMetrics(Font a) {
    return state.getFontMetrics(a);
  }

  @Override
  public Rectangle getClipBounds() {
    return state.getClipBounds();
  }

  @Override
  public void clipRect(int a, int b, int c, int d) {
    state.clipRect(a, b, c, d);
  }

  @Override
  public void setClip(int a, int b, int c, int d) {
    state.setClip(a, b, c, d);
  }

  @Override
  public Shape getClip() {
    return state.getClip();
  }

  @Override
  public void setClip(Shape a) {
    state.setClip(a);
  }

  @Override
  public void dispose() {
    state.dispose();
  }

  // nothing else leaves a mark

  @Override
  public void draw(Shape a) {}

  @Override
  public boolean drawImage(Image a, AffineTransform b, ImageObserver c) {
    return true;
  }

  @Override
  public void drawImage(BufferedImage a, BufferedImageOp b, int c, int d) {}

  @Override
  public void drawRenderedImage(RenderedImage a, AffineTransform b) {}

  @Override
  public void drawRenderableImage(RenderableImage a, AffineTransform b) {}

  @Override
  public void drawGlyphVector(GlyphVector a, float b, float c) {}

  @Override
  public void fill(Shape a) {}

  @Override
  public void copyArea(int a, int b, int c, int d, int e, int f) {}

  @Override
  public void drawLine(int a, int b, int c, int d) {}

  @Override
  public void fillRect(int a, int b, int c, int d) {}

  @Override
  public void clearRect(int a, int b, int c, int d) {}

  @Override
  public void drawRoundRect(int a, int b, int c, int d, int e, int f) {}

  @Override
  public void fillRoundRect(int a, int b, int c, int d, int e, int f) {}

  @Override
  public void drawOval(int a, int b, int c, int d) {}

  @Override
  public void fillOval(int a, int b, int c, int d) {}

  @Override
  public void drawArc(int a, int b, int c, int d, int e, int f) {}

  @Override
  public void fillArc(int a, int b, int c, int d, int e, int f) {}

  @Override
  public void drawPolyline(int[] a, int[] b, int c) {}

  @Override
  public void drawPolygon(int[] a, int[] b, int c) {}

  @Override
  public void fillPolygon(int[] a, int[] b, int c) {}

  @Override
  public boolean drawImage(Image a, int b, int c, ImageObserver d) {
    return true;
  }

  @Override
  public boolean drawImage(Image a, int b, int c, int d, int e, ImageObserver f) {
    return true;
  }

  @Override
  public boolean drawImage(Image a, int b, int c, Color d, ImageObserver e) {
    return true;
  }

  @Override
  public boolean drawImage(Image a, int b, int c, int d, int e, Color f, ImageObserver g) {
    return true;
  }

  @Override
  public boolean drawImage(
      Image a, int b, int c, int d, int e, int f, int g, int h, int i, ImageObserver j) {
    return true;
  }

  @Override
  public boolean drawImage(
      Image a, int b, int c, int d, int e, int f, int g, int h, int i, Color j, ImageObserver k) {
    return true;
  }

  @Override
  public void drawString(String s, int x, int y) {
    drawString(s, (float) x, (float) y);
  }

  @Override
  public void drawString(AttributedCharacterIterator a, int x, int y) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void drawString(AttributedCharacterIterator a, float x, float y) {
    throw new UnsupportedOperationException();
  }
}
