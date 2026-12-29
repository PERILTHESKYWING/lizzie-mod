package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import java.awt.Frame;
import java.awt.Rectangle;
import java.awt.geom.Area;
import java.util.List;
import org.json.JSONArray;

/** Where a window goes back to after a restart. */
public final class WindowPlace {
  private WindowPlace() {}

  /** Whether the window fills its screen, or will when it comes back from the task bar. */
  public static boolean isMaximized(int extendedState) {
    return (extendedState & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
  }

  /**
   * The place to keep: where the window is, or for a maximized one where it was before that ({@code
   * before}, empty when it was never seen there). Null when that is not known. Zero and negative
   * places are real ones: a window against the left edge, or on a screen left of the main one.
   */
  public static Rectangle toKeep(int extendedState, Rectangle now, Rectangle before) {
    if (!isMaximized(extendedState)) return now;
    return before.isEmpty() ? null : before;
  }

  /** Keeps "Always on top" for the next start and for the file dialogs, which put it back. */
  static void rememberOnTop(Config config, boolean onTop) {
    config.mainsalwaysontop = onTop;
    config.uiConfig.put("mains-always-ontop", onTop);
  }

  /** The place kept as x, y, width and height from {@code first} on in {@code numbers}. */
  static Rectangle saved(JSONArray numbers, int first) {
    return new Rectangle(
        numbers.getInt(first),
        numbers.getInt(first + 1),
        numbers.getInt(first + 2),
        numbers.getInt(first + 3));
  }

  /** The kept place, moved onto a screen that is there when its own was unplugged. */
  public static Rectangle onScreen(JSONArray numbers, int first) {
    return onScreen(saved(numbers, first));
  }

  static Rectangle onScreen(Rectangle kept) {
    return onScreen(kept, LizzieFrame.availableScreenWorkAreas());
  }

  static Rectangle onScreen(Rectangle kept, List<Rectangle> screens) {
    Area unseen = new Area(kept);
    for (Rectangle screen : screens) unseen.subtract(new Area(screen));
    if (unseen.isEmpty() && !kept.isEmpty()) return kept; // on one screen or spread over several
    return LizzieFrame.fitWindowBounds(kept, screens);
  }
}
