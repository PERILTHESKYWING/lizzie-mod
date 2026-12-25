package featurecat.lizzie.gui;

import java.awt.Color;

/** The phone's stand-in: the green of the valley, which the training tools have on the desktop. */
final class XianjingStyle {
  private static final int GREEN_LIFT = 34;

  private XianjingStyle() {}

  /** See the desktop's {@code XianjingStyle.toRoom}, for its greys. */
  static Color room(Color colour) {
    double light =
        0.2126 * colour.getRed() + 0.7152 * colour.getGreen() + 0.0722 * colour.getBlue();
    double cool = 1 - light / 255;
    light += GREEN_LIFT * cool * cool;
    return new Color(
        clamp(light * (1.02 - 0.32 * cool)),
        clamp(light * (1.0 + 0.08 * cool)),
        clamp(light * (0.95 - 0.05 * cool)),
        colour.getAlpha());
  }

  private static int clamp(double value) {
    return (int) Math.round(Math.max(0, Math.min(255, value)));
  }
}
