package page.awt;

import java.util.HashMap;
import java.util.Map;

public class BorderLayout implements LayoutManager {
  public static final String NORTH = "North";
  public static final String SOUTH = "South";
  public static final String EAST = "East";
  public static final String WEST = "West";
  public static final String CENTER = "Center";
  public static final String PAGE_START = NORTH;
  public static final String PAGE_END = SOUTH;
  public static final String LINE_START = WEST;
  public static final String LINE_END = EAST;

  private final int across;
  private final int down;
  private final Map<String, Component> places = new HashMap<>();

  public BorderLayout() {
    this(0, 0);
  }

  public BorderLayout(int across, int down) {
    this.across = across;
    this.down = down;
  }

  @Override
  public void addLayoutComponent(String name, Component part) {
    places.put(name == null ? CENTER : name, part);
  }

  @Override
  public void removeLayoutComponent(Component part) {
    places.values().remove(part);
  }

  private Component at(String place) {
    Component part = places.get(place);
    return part != null && part.isVisible() ? part : null;
  }

  @Override
  public Dimension preferredLayoutSize(Container parent) {
    int width = 0;
    int height = 0;
    for (String place : new String[] {WEST, CENTER, EAST}) {
      Component part = at(place);
      if (part == null) continue;
      Dimension size = part.getPreferredSize();
      width += size.width + (place.equals(CENTER) ? 0 : across);
      height = Math.max(height, size.height);
    }
    for (String place : new String[] {NORTH, SOUTH}) {
      Component part = at(place);
      if (part == null) continue;
      Dimension size = part.getPreferredSize();
      width = Math.max(width, size.width);
      height += size.height + down;
    }
    Insets border = parent.getInsets();
    return new Dimension(width + border.left + border.right, height + border.top + border.bottom);
  }

  @Override
  public Dimension minimumLayoutSize(Container parent) {
    return new Dimension(0, 0);
  }

  @Override
  public void layoutContainer(Container parent) {
    Insets border = parent.getInsets();
    int left = border.left;
    int top = border.top;
    int right = parent.getWidth() - border.right;
    int bottom = parent.getHeight() - border.bottom;
    Component north = at(NORTH);
    if (north != null) {
      north.setSize(right - left, north.getHeight());
      int height = north.getPreferredSize().height;
      north.setBounds(left, top, right - left, height);
      top += height + down;
    }
    Component south = at(SOUTH);
    if (south != null) {
      south.setSize(right - left, south.getHeight());
      int height = south.getPreferredSize().height;
      south.setBounds(left, bottom - height, right - left, height);
      bottom -= height + down;
    }
    Component east = at(EAST);
    if (east != null) {
      int width = east.getPreferredSize().width;
      east.setBounds(right - width, top, width, Math.max(0, bottom - top));
      right -= width + across;
    }
    Component west = at(WEST);
    if (west != null) {
      int width = west.getPreferredSize().width;
      west.setBounds(left, top, width, Math.max(0, bottom - top));
      left += width + across;
    }
    Component center = at(CENTER);
    if (center != null) {
      center.setBounds(left, top, Math.max(0, right - left), Math.max(0, bottom - top));
    }
  }
}
