package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * The mist of the mountain: it lies where nothing is known yet. One soft edge as wide as the
 * picture, with two bands of mist that drift along it; it sinks to open a picture, and rises to put
 * another one in its place.
 */
final class BossMist {
  /** The height of the soft edge, as a share of the picture's. */
  private static final double SOFT = 0.34;

  /** Half the height of the mist that puts one picture in place of another. */
  private static final double WALL = 0.24;

  /** How high the bands of mist are: the last of them has to be gone at the end too. */
  private static final int BAND = 320;

  private BossMist() {}

  /**
   * Lies over a picture from 0, 0 on.
   *
   * @param t from 0, all in mist but for a first sight of the sky, to 1, all clear
   */
  static void open(Graphics2D g, BossArt art, int width, int height, double t) {
    if (t >= 1 || width <= 0 || height <= 0) return;
    java.awt.Shape clip = g.getClip();
    g.clipRect(0, 0, width, height);
    int soft = (int) Math.round(height * SOFT);
    double sunk = Math.pow(t, 1.35);
    int edge = (int) Math.round((height + soft * 0.4) * sunk);
    BufferedImage veil = art.picture("veil");
    g.drawImage(veil, 0, edge, width, soft, null);
    if (edge + soft < height) {
      g.setColor(BossArt.MIST);
      g.fillRect(0, edge + soft, width, height - edge - soft);
    }
    band(g, art, width, 260 + 210 * t, edge - soft * 0.25, 0.9);
    band(g, art, width, 760 - 240 * t, edge + soft * 0.3, 0.9);
    g.setClip(clip);
  }

  /** The line between two pictures while mist rises from the foot of the screen to its top. */
  static int line(int height, double t) {
    double soft = height * WALL;
    return (int) Math.round(height + soft - (height + 2 * soft + BAND) * t);
  }

  /** The mist on that line: above it is the old picture, below it the new one. */
  static void rise(Graphics2D g, BossArt art, int width, int height, double t) {
    if (t <= 0 || t >= 1) return;
    int soft = (int) Math.round(height * WALL);
    int line = line(height, t);
    g.drawImage(art.picture("fog"), 0, line - soft, width, 2 * soft, null);
    band(g, art, width, 300 + 160 * t, line - soft * 0.95, 0.85);
    band(g, art, width, 820 - 190 * t, line - soft * 0.05, 0.85);
  }

  private static void band(
      Graphics2D g, BossArt art, int width, double across, double down, double alpha) {
    BufferedImage mist = art.picture("mist");
    if (mist.getWidth() < 32) return;
    Composite old = g.getComposite();
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
    int from = -Math.floorMod((int) Math.round(across), mist.getWidth());
    for (int x = from; x < width; x += mist.getWidth()) {
      g.drawImage(mist, x, (int) Math.round(down), null);
    }
    g.setComposite(old);
  }
}
