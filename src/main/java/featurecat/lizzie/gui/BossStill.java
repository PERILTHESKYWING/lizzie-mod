package featurecat.lizzie.gui;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import javax.swing.JComponent;

/**
 * The stage as it stands while a film plays over it, painted once: the board with all its stones is
 * the same behind every picture of the film. (On the phone every part has a canvas of its own and
 * nothing behind a film is painted again, so there this class has nothing to do.)
 */
final class BossStill {
  private BufferedImage still;

  /** The stage may look different from now on. */
  void drop() {
    still = null;
  }

  void paint(Graphics2D g, JComponent stage) {
    AffineTransform view = g.getTransform();
    double scale = Math.max(1, view.getScaleX());
    int width = (int) Math.ceil(stage.getWidth() * scale);
    int height = (int) Math.ceil(stage.getHeight() * scale);
    if (width <= 0 || height <= 0) return;
    if (still == null || still.getWidth() != width || still.getHeight() != height) {
      still = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
      Graphics2D s = still.createGraphics();
      s.setColor(BossArt.MIST);
      s.fillRect(0, 0, width, height);
      s.scale(scale, scale);
      stage.print(s);
      s.dispose();
    }
    g.scale(1 / scale, 1 / scale);
    g.drawImage(still, 0, 0, null);
    g.setTransform(view);
  }
}
