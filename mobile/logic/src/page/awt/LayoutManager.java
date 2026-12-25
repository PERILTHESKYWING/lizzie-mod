package page.awt;

public interface LayoutManager {
  void addLayoutComponent(String name, Component part);

  void removeLayoutComponent(Component part);

  Dimension preferredLayoutSize(Container parent);

  Dimension minimumLayoutSize(Container parent);

  void layoutContainer(Container parent);
}
