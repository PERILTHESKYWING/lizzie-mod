package page.awt;

import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.JSBody;
import org.teavm.jso.browser.Window;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.dom.events.MouseEvent;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.dom.html.HTMLElement;
import org.teavm.jso.dom.html.TextRectangle;
import page.awt.event.HierarchyBoundsAdapter;
import page.awt.event.HierarchyEvent;
import page.awt.event.MouseListener;
import page.awt.event.MouseMotionListener;
import page.awt.event.MouseWheelListener;

/**
 * A part of the window as an element of the page. It sits where its parent's layout puts it, and
 * has a canvas of its own as soon as it paints something.
 */
public abstract class Component {
  private final HTMLElement element = HTMLDocument.current().createElement(tag());
  private HTMLCanvasElement canvas;
  private Tiles tiles;
  private Rectangle painted;
  private Container parent;
  private int x;
  private int y;
  private int width;
  private int height;
  private boolean visible = true;
  private boolean enabled = true;
  private boolean stale = true;
  private boolean aiming;
  private Color background;
  private Color foreground = Color.BLACK;
  private Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
  private Dimension preferred;
  private final List<HierarchyBoundsAdapter> above = new ArrayList<>();
  private final List<MouseListener> mouse = new ArrayList<>();
  private final List<MouseMotionListener> motion = new ArrayList<>();

  protected Component() {
    element.getStyle().setProperty("position", "absolute");
  }

  protected String tag() {
    return "div";
  }

  public final HTMLElement element() {
    return element;
  }

  public Container getParent() {
    return parent;
  }

  void setParent(Container parent) {
    this.parent = parent;
  }

  // Its place

  public int getX() {
    return x;
  }

  public int getY() {
    return y;
  }

  public int getWidth() {
    return width;
  }

  public int getHeight() {
    return height;
  }

  public Rectangle getBounds() {
    return new Rectangle(x, y, width, height);
  }

  public Dimension getSize() {
    return new Dimension(width, height);
  }

  public void setBounds(Rectangle bounds) {
    setBounds(bounds.x, bounds.y, bounds.width, bounds.height);
  }

  public void setLocation(int x, int y) {
    setBounds(x, y, width, height);
  }

  public void setSize(int width, int height) {
    setBounds(x, y, width, height);
  }

  public void setBounds(int x, int y, int width, int height) {
    if (x == this.x && y == this.y && width == this.width && height == this.height) return;
    boolean moved = width == this.width && height == this.height;
    this.x = x;
    this.y = y;
    this.width = width;
    this.height = height;
    element.getStyle().setProperty("left", Screen.css(x));
    element.getStyle().setProperty("top", Screen.css(y));
    element.getStyle().setProperty("width", Screen.css(width));
    element.getStyle().setProperty("height", Screen.css(height));
    if (moved) return;
    stale = true;
    Screen.layout();
  }

  public Dimension getPreferredSize() {
    return preferred == null ? new Dimension(0, 0) : preferred;
  }

  public void setPreferredSize(Dimension size) {
    preferred = size;
    revalidate();
  }

  protected final boolean hasPreferredSize() {
    return preferred != null;
  }

  public void setMinimumSize(Dimension size) {}

  public void setMaximumSize(Dimension size) {}

  public boolean isVisible() {
    return visible;
  }

  public void setVisible(boolean visible) {
    if (visible == this.visible) return;
    this.visible = visible;
    if (visible) element.getStyle().removeProperty("display");
    else element.getStyle().setProperty("display", "none");
    revalidate();
    if (visible) repaint();
  }

  public boolean isDisplayable() {
    return parent == null ? Screen.holds(this) : parent.isDisplayable();
  }

  /** Whether the page shows it. */
  public boolean isShowing() {
    return visible && (parent == null ? Screen.holds(this) : parent.isShowing());
  }

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    if (enabled == this.enabled) return;
    this.enabled = enabled;
    repaint();
  }

  public void revalidate() {
    Screen.layout();
  }

  public void validate() {}

  public boolean contains(int x, int y) {
    return x >= 0 && y >= 0 && x < width && y < height;
  }

  // Its look

  public Color getBackground() {
    return background;
  }

  public void setBackground(Color color) {
    background = color;
    repaint();
  }

  public Color getForeground() {
    return foreground;
  }

  public void setForeground(Color color) {
    foreground = color;
    repaint();
  }

  public Font getFont() {
    return font;
  }

  public void setFont(Font font) {
    this.font = font;
    revalidate();
    repaint();
  }

  public FontMetrics getFontMetrics(Font font) {
    return new FontMetrics(font);
  }

  public void setCursor(Cursor cursor) {
    element.getStyle().setProperty("cursor", cursor.css());
  }

  public boolean requestFocusInWindow() {
    element.focus();
    return true;
  }

  public boolean isFocusOwner() {
    return HTMLDocument.current().getActiveElement() == element;
  }

  public void repaint() {
    stale = true;
    Screen.paint();
  }

  /** Only a part changed. */
  public void repaint(Rectangle part) {
    repaint(part.x, part.y, part.width, part.height);
  }

  public void repaint(int x, int y, int width, int height) {
    if (tiles == null) {
      repaint();
      return;
    }
    tiles.spoil(y, height);
    Screen.paint();
  }

  /**
   * It may be many screens high: only the part that is seen is painted, on pieces of its own, and
   * the finger that moves up or down rolls the page.
   */
  public void beLong() {
    if (tiles == null) tiles = new Tiles(this);
    element.getStyle().setProperty("touch-action", "pan-y");
  }

  /** The part of it that is on the screen, or that is painted just now. */
  public Rectangle getVisibleRect() {
    if (painted == null) return onScreen();
    return new Rectangle(painted.x, painted.y, painted.width, painted.height);
  }

  /** Paints the part the graphics are clipped to. */
  final void paintPart(Graphics2D g, Rectangle part) {
    painted = part;
    try {
      paint(g);
    } finally {
      painted = null;
    }
  }

  /** The part of it that is on the screen. */
  final Rectangle onScreen() {
    TextRectangle place = element.getBoundingClientRect();
    double top = Math.max(0, -place.getTop() / Screen.scale());
    double bottom = Math.min(height, (Screen.height() - place.getTop()) / Screen.scale());
    if (bottom <= top) return new Rectangle(0, 0, 0, 0);
    return new Rectangle(0, (int) top, width, (int) Math.ceil(bottom) - (int) top);
  }

  /** Rolls the page so far that a part of it can be seen. */
  public void scrollRectToVisible(Rectangle part) {
    double top = element.getBoundingClientRect().getTop();
    roll(element, top + part.y * Screen.scale(), top + (part.y + part.height) * Screen.scale());
  }

  @JSBody(
      params = {"element", "top", "bottom"},
      script =
          """
          var at = element.parentElement;
          while (at && !(at.scrollHeight > at.clientHeight + 1
              && /auto|scroll/.test(getComputedStyle(at).overflowY))) at = at.parentElement;
          if (!at) return;
          var box = at.getBoundingClientRect();
          var by = top < box.top ? top - box.top : bottom > box.bottom ? bottom - box.bottom : 0;
          if (by) at.scrollBy({ top: by, behavior: 'smooth' });
          """)
  private static native void roll(HTMLElement element, double top, double bottom);

  /** Paints itself and what it holds, as far as they changed. */
  void refresh() {
    if (!visible) return;
    if (width <= 0 || height <= 0) {
      // a text that says nothing any more has no height, and its old words would stay
      if (canvas != null) size(0, 0);
      return;
    }
    if (tiles != null) {
      if (stale) tiles.spoil(0, height);
      stale = false;
      tiles.paint();
      return;
    }
    if (stale) {
      stale = false;
      paintOver();
    }
  }

  final boolean isStale() {
    return stale;
  }

  final void spoil() {
    stale = true;
  }

  private void paintOver() {
    double pixels = Screen.pixels();
    if (canvas != null) {
      int across = (int) Math.ceil(width * pixels);
      int down = (int) Math.ceil(height * pixels);
      if (canvas.getWidth() != across || canvas.getHeight() != down) size(across, down);
      else {
        CanvasRenderingContext2D context = context();
        context.setTransform(1, 0, 0, 1, 0, 0);
        context.clearRect(0, 0, across, down);
      }
    }
    Graphics2D g = new Graphics2D(this::context, pixels);
    paint(g);
    g.dispose();
  }

  protected void paint(Graphics2D g) {}

  private CanvasRenderingContext2D context() {
    if (canvas == null) {
      canvas = HTMLDocument.current().createElement("canvas").cast();
      double pixels = Screen.pixels();
      size((int) Math.ceil(width * pixels), (int) Math.ceil(height * pixels));
      canvas.getStyle().setProperty("position", "absolute");
      canvas.getStyle().setProperty("left", "0");
      canvas.getStyle().setProperty("top", "0");
      canvas.getStyle().setProperty("pointer-events", "none");
      element.insertBefore(canvas, element.getFirstChild());
    }
    return (CanvasRenderingContext2D) canvas.getContext("2d");
  }

  private void size(int across, int down) {
    canvas.setWidth(across);
    canvas.setHeight(down);
    double ratio = Screen.pixels() / Screen.scale();
    canvas.getStyle().setProperty("width", across / ratio + "px");
    canvas.getStyle().setProperty("height", down / ratio + "px");
  }

  // What the hand does

  public void addMouseListener(MouseListener listener) {
    if (mouse.isEmpty()) {
      element.addEventListener("pointerenter", e -> each(e.cast(), MouseListener::mouseEntered));
      element.addEventListener("pointerleave", e -> each(e.cast(), MouseListener::mouseExited));
      element.addEventListener(
          "click",
          e -> {
            MouseEvent event = e.cast();
            if (aiming || !contains(across(event), down(event))) return;
            event.stopPropagation();
            press(event);
          });
    }
    mouse.add(listener);
  }

  /** There is no wheel on a phone. */
  public void addMouseWheelListener(MouseWheelListener listener) {}

  public void addHierarchyBoundsListener(HierarchyBoundsAdapter listener) {
    above.add(listener);
  }

  final void resizedAbove(Component changed) {
    for (HierarchyBoundsAdapter each : above) each.ancestorResized(new HierarchyEvent(changed));
  }

  public void addMouseMotionListener(MouseMotionListener listener) {
    if (motion.isEmpty()) {
      element.addEventListener("pointermove", e -> aim(e.cast()));
    }
    motion.add(listener);
  }

  /**
   * A finger on it moves the mouse, as on the app's board, and leaving the glass is the click; so
   * the page does not scroll here.
   */
  public void aimWithFinger() {
    aiming = true;
    element.getStyle().setProperty("touch-action", "none");
    element.addEventListener("pointerdown", e -> aim(e.cast()));
    element.addEventListener(
        "pointerup",
        e -> {
          MouseEvent event = e.cast();
          if (contains(across(event), down(event))) press(event);
          each(event, MouseListener::mouseExited);
        });
    element.addEventListener("pointercancel", e -> each(e.cast(), MouseListener::mouseExited));
  }

  private void aim(MouseEvent event) {
    page.awt.event.MouseEvent told = event(event);
    for (MouseMotionListener each : List.copyOf(motion)) each.mouseMoved(told);
  }

  private void press(MouseEvent event) {
    // a part of a long page that is out of sight may know nothing yet of what lies there
    if (tiles != null) {
      int at = down(event) - 1;
      paintPart(Graphics2D.blind(0, at, width, 3), new Rectangle(0, at, width, 3));
    }
    each(event, MouseListener::mousePressed);
    each(event, MouseListener::mouseReleased);
    each(event, MouseListener::mouseClicked);
  }

  private interface Heard {
    void tell(MouseListener listener, page.awt.event.MouseEvent event);
  }

  private void each(MouseEvent event, Heard heard) {
    page.awt.event.MouseEvent told = event(event);
    for (MouseListener listener : List.copyOf(mouse)) heard.tell(listener, told);
  }

  private page.awt.event.MouseEvent event(MouseEvent event) {
    return new page.awt.event.MouseEvent(this, across(event), down(event));
  }

  private int across(MouseEvent event) {
    return (int)
        ((event.getClientX() - element.getBoundingClientRect().getLeft()) / Screen.scale());
  }

  private int down(MouseEvent event) {
    return (int) ((event.getClientY() - element.getBoundingClientRect().getTop()) / Screen.scale());
  }

  static double ratio() {
    return Math.max(1, Math.min(3, Window.current().getDevicePixelRatio()));
  }
}
