package featurecat.lizzie.gui;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Makes pictures smaller, in place of the desktop's class of that name: the browser does it well. */
final class AreaScaler {
  private AreaScaler() {}

  static BufferedImage scale(BufferedImage source, int width, int height) {
    BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.drawImage(source, 0, 0, width, height, null);
    g.dispose();
    return out;
  }
}
