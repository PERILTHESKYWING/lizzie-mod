package page.swing;

import org.teavm.jso.browser.Window;
import page.awt.Component;
import page.awt.Container;

public final class SwingUtilities {
  private SwingUtilities() {}

  public static void invokeLater(Runnable task) {
    Window.setTimeout(task::run, 0);
  }

  public static boolean isEventDispatchThread() {
    return true;
  }

  public static Object getWindowAncestor(Component part) {
    return null;
  }

  public static Container getAncestorOfClass(Class<?> type, Component part) {
    Container at = part.getParent();
    while (at != null && !type.isInstance(at)) at = at.getParent();
    return at;
  }
}
