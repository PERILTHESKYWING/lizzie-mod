package featurecat.lizzie.gui;

import java.awt.Rectangle;

/** How a painting is laid on a stage so that its one important spot is where nothing covers it. */
final class BossFrame {
  private BossFrame() {}

  /**
   * @param wide how wide the painting is, and {@code high} how high
   * @param spot what of it has to be seen
   * @param all the area the painting has to cover, from 0, 0 on
   * @param scene where the spot belongs
   * @param down when the spot does not fit, 0 keeps its top and 1 its foot in the scene
   */
  static Rectangle of(
      int wide, int high, Rectangle spot, Rectangle all, Rectangle scene, double down) {
    double fit = Math.min(scene.width / (double) spot.width, scene.height / (double) spot.height);
    double scale = Math.max(fit, Math.max(all.width / (double) wide, all.height / (double) high));
    int width = (int) Math.ceil(wide * scale);
    int height = (int) Math.ceil(high * scale);
    double x = scene.getCenterX() - spot.getCenterX() * scale;
    double y = scene.y + (scene.height - spot.height * scale) * down - spot.y * scale;
    return new Rectangle(
        Math.max(all.width - width, Math.min(0, (int) Math.round(x))),
        Math.max(all.height - height, Math.min(0, (int) Math.round(y))),
        width,
        height);
  }
}
