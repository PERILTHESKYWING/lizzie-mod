package page.swing;

import page.awt.Dimension;
import page.awt.Rectangle;

public interface Scrollable {
  Dimension getPreferredScrollableViewportSize();

  int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction);

  int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction);

  boolean getScrollableTracksViewportWidth();

  boolean getScrollableTracksViewportHeight();
}
