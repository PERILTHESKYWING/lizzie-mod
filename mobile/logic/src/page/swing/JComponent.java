package page.swing;

import java.util.HashMap;
import java.util.Map;
import org.teavm.jso.browser.Performance;
import page.accessibility.AccessibleContext;
import page.awt.Container;
import page.awt.Graphics;
import page.awt.Graphics2D;
import page.awt.Insets;
import page.swing.border.Border;

public abstract class JComponent extends Container {
  protected AccessibleContext accessibleContext;
  private Border border;
  private boolean opaque;
  private final Map<Object, Object> properties = new HashMap<>();

  public abstract class AccessibleJComponent extends AccessibleContext {
    @Override
    public void setAccessibleName(String name) {
      super.setAccessibleName(name);
      element().setAttribute("aria-label", name == null ? "" : name);
    }
  }

  public AccessibleContext getAccessibleContext() {
    if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {};
    return accessibleContext;
  }

  public void setBorder(Border border) {
    this.border = border;
    revalidate();
    repaint();
  }

  @Override
  public Insets getInsets() {
    return border == null ? super.getInsets() : border.insets();
  }

  public boolean isOpaque() {
    return opaque;
  }

  public void setOpaque(boolean opaque) {
    this.opaque = opaque;
    repaint();
  }

  public void setToolTipText(String text) {}

  public void putClientProperty(Object key, Object value) {
    properties.put(key, value);
  }

  public Object getClientProperty(Object key) {
    return properties.get(key);
  }

  @Override
  protected void paint(Graphics2D g) {
    boolean filled = opaque && getBackground() != null;
    element().getStyle().setProperty("background", filled ? getBackground().css() : "none");
    paintComponent(g);
  }

  protected void paintComponent(Graphics g) {}

  static double now() {
    return Performance.now();
  }
}
