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
 * <p>Owners call {@link #markPainted} after drawing on a layer, never before. The board's layer is
 * drawn on the event thread but cleared by the engine reader too ({@code Board.place} reaches
 * {@code BoardRenderer.clearAfterMove}); marking after drawing means a layer with pixels always
 * ends up marked: a clear that runs between the drawing and the mark finds it unmarked and leaves
 * it, and the mark then follows. The set is guarded, since both threads use it.
 */
final class BlankLayers {
  // Images compare by identity; weak, so layers replaced after a resize are not kept alive.
  private final Set<BufferedImage> painted = Collections.newSetFromMap(new WeakHashMap<>());

  /** Notes that {@code layer} has visible pixels now. Call after drawing on it. */
  synchronized void markPainted(BufferedImage layer) {
    painted.add(layer);
  }

  synchronized boolean isPainted(BufferedImage layer) {
    return painted.contains(layer);
  }

  private synchronized boolean unmark(BufferedImage layer) {
    return painted.remove(layer);
  }

  /** Makes {@code layer} fully transparent; does nothing when nothing was drawn on it. */
  void clear(BufferedImage layer) {
    if (!unmark(layer)) return;
    Graphics2D g = layer.createGraphics();
    g.setComposite(AlphaComposite.Clear);
    g.fillRect(0, 0, layer.getWidth(), layer.getHeight());
    g.dispose();
  }

  /** Draws {@code layer} at ({@code x}, {@code y}) unless nothing was drawn on it. */
  void draw(Graphics2D g, BufferedImage layer, int x, int y) {
    if (isPainted(layer)) g.drawImage(layer, x, y, null);
  }
}
