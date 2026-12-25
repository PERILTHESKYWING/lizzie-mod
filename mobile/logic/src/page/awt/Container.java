package page.awt;

import java.util.ArrayList;
import java.util.List;

public class Container extends Component {
  private final List<Component> parts = new ArrayList<>();
  private LayoutManager layout;

  public void setLayout(LayoutManager layout) {
    this.layout = layout;
    revalidate();
  }

  public LayoutManager getLayout() {
    return layout;
  }

  public Insets getInsets() {
    return new Insets(0, 0, 0, 0);
  }

  public Component add(Component part) {
    add(part, null);
    return part;
  }

  public void add(Component part, Object place) {
    if (part.getParent() != null) part.getParent().remove(part);
    parts.add(part);
    part.setParent(this);
    element().appendChild(part.element());
    if (layout != null) {
      if (place != null || layout instanceof BorderLayout) {
        layout.addLayoutComponent((String) place, part);
      }
    }
    revalidate();
    part.repaint();
  }

  public void remove(Component part) {
    if (!parts.remove(part)) return;
    if (layout != null) layout.removeLayoutComponent(part);
    part.setParent(null);
    element().removeChild(part.element());
    revalidate();
  }

  public void remove(int index) {
    remove(parts.get(index));
  }

  public void removeAll() {
    while (!parts.isEmpty()) remove(parts.size() - 1);
  }

  public Component[] getComponents() {
    return parts.toArray(new Component[0]);
  }

  public Component getComponent(int index) {
    return parts.get(index);
  }

  public int getComponentCount() {
    return parts.size();
  }

  @Override
  public void setBounds(int x, int y, int width, int height) {
    boolean resized = width != getWidth() || height != getHeight();
    super.setBounds(x, y, width, height);
    if (resized) for (Component part : List.copyOf(parts)) part.resizedAbove(this);
  }

  public void doLayout() {
    if (layout != null) layout.layoutContainer(this);
  }

  @Override
  public Dimension getPreferredSize() {
    if (hasPreferredSize() || layout == null) return super.getPreferredSize();
    return layout.preferredLayoutSize(this);
  }

  /** Lays out itself and everything it holds. */
  void arrange() {
    if (!isVisible()) return;
    doLayout();
    for (Component part : List.copyOf(parts)) {
      if (part instanceof Container holder) holder.arrange();
    }
  }

  @Override
  void refresh() {
    if (!isVisible()) return;
    boolean all = isStale();
    super.refresh();
    for (Component part : List.copyOf(parts)) {
      if (all) part.spoil();
      part.refresh();
    }
  }
}
