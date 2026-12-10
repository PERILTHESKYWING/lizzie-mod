package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Remembers which reusable transparent layers have something drawn on them, so that a blank one is
 * neither cleared nor blended onto the board. Blending a fully transparent image changes no pixel,
 * so skipping it draws exactly the same frame; it saves a full-board pass on every repaint (the
 * layer of candidates past the 20th is usually empty).
 *
 * <p>Event thread only, like the renderer that owns the layers.
 */
final class BlankLayers {
  // Images compare by identity; weak, so layers replaced after a resize are not kept alive.
  private final Set<BufferedImage> painted = Collections.newSetFromMap(new WeakHashMap<>());

  /** Notes that {@code layer} may have visible pixels now. Call before or after drawing on it. */
  void markPainted(BufferedImage layer) {
    painted.add(layer);
  }

  boolean isPainted(BufferedImage layer) {
    return painted.contains(layer);
  }

  /** Makes {@code layer} fully transparent; does nothing when nothing was drawn on it. */
  void clear(BufferedImage layer) {
    if (!painted.remove(layer)) return;
    Graphics2D g = layer.createGraphics();
    g.setComposite(AlphaComposite.Clear);
    g.fillRect(0, 0, layer.getWidth(), layer.getHeight());
    g.dispose();
  }

  /** Draws {@code layer} at ({@code x}, {@code y}) unless nothing was drawn on it. */
  void draw(Graphics2D g, BufferedImage layer, int x, int y) {
    if (painted.contains(layer)) g.drawImage(layer, x, y, null);
  }
}
