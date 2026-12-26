package page.awt;

import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.browser.Window;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.dom.html.HTMLElement;

/**
 * The places of the page that hold parts of the desktop's window. Once a frame it lays out and
 * paints what changed.
 */
public final class Screen {
  private static final int PASSES = 4;

  private static final List<Component> ROOTS = new ArrayList<>();
  private static double scale = 1;
  private static boolean waiting;
  private static boolean loose = true;

  private Screen() {}

  /** How much larger than on the desktop everything is, in CSS pixels. */
  public static double scale() {
    return scale;
  }

  /** Every place on the page follows by itself; only what is painted has to be painted again. */
  public static void setScale(double value) {
    if (value == scale) return;
    scale = value;
    HTMLElement page = HTMLDocument.current().getDocumentElement();
    page.getStyle().setProperty("--desktop", String.valueOf(value));
    for (Component root : ROOTS) root.repaint();
  }

  /** A length of the desktop on the page. */
  static String css(int length) {
    return "calc(" + length + "px * var(--desktop, 1))";
  }

  /** Canvas pixels for one pixel of the desktop. */
  static double pixels() {
    return scale * Component.ratio();
  }

  public static void hold(Component root) {
    if (!ROOTS.contains(root)) ROOTS.add(root);
    layout();
    root.repaint();
  }

  public static void drop(Component root) {
    ROOTS.remove(root);
  }

  /** The height of the window in CSS pixels. */
  static double height() {
    return Window.current().getInnerHeight();
  }

  public static boolean isHeld(Component root) {
    return holds(root);
  }

  static boolean holds(Component root) {
    return ROOTS.contains(root);
  }

  static void layout() {
    loose = true;
    paint();
  }

  static void paint() {
    if (waiting) return;
    waiting = true;
    Window.requestAnimationFrame(time -> frame());
  }

  private static void frame() {
    waiting = false;
    arrange();
    for (Component root : List.copyOf(ROOTS)) root.refresh();
  }

  /** Lays out until nothing moves: the height of wrapped text follows from its width. */
  public static void arrange() {
    for (int i = 0; i < PASSES && loose; i++) {
      loose = false;
      for (Component root : List.copyOf(ROOTS)) {
        if (root instanceof Container holder) holder.arrange();
      }
    }
    loose = false;
  }

  /** The room between two parts of a column: a phone has less of it than a window. */
  public static int gap(int desktop) {
    return desktop <= 8 ? desktop : 8 + Math.round((desktop - 8) * 0.4f);
  }
}
