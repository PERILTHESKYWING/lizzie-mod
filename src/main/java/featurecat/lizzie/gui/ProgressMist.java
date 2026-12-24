package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * A painting of hills with mist in front of it. The mist is the picture's own light, row by row,
 * without the hills and mixed with the white of the morning; what is behind it comes out as it
 * clears.
 */
final class ProgressMist {
  private final String picture;
  private final double across;
  private final double down;
  private BufferedImage clear;
  private BufferedImage mist;

  /** The arguments of {@link ProgressStyle#cover}. */
  ProgressMist(String picture, double across, double down) {
    this.picture = picture;
    this.across = across;
    this.down = down;
  }

  /**
   * @param share how clear it is, from 0 (only mist) to 1 (the picture)
   */
  void paint(Graphics2D g, int width, int height, double share) {
    if (width <= 0 || height <= 0) return;
    double scale = Math.max(1, g.getTransform().getScaleX());
    int w = (int) Math.ceil(width * scale);
    int h = (int) Math.ceil(height * scale);
    if (clear == null || clear.getWidth() != w || clear.getHeight() != h) {
      clear = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
      Graphics2D on = clear.createGraphics();
      ProgressStyle.cover(on, ProgressStyle.picture(picture), 0, 0, w, h, across, down);
      on.dispose();
      mist = rows(clear);
    }
    float shown = (float) Math.max(0, Math.min(1, share));
    if (shown < 1) g.drawImage(mist, 0, 0, width, height, null);
    if (shown <= 0) return;
    Composite old = g.getComposite();
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, shown));
    g.drawImage(clear, 0, 0, width, height, null);
    g.setComposite(old);
  }

  /** Each row in its mean colour, smoothed so that no edge of a mountain is left. */
  private static BufferedImage rows(BufferedImage im) {
    int w = im.getWidth();
    int h = im.getHeight();
    double[][] sums = new double[h + 1][3];
    int[] row = new int[w];
    for (int y = 0; y < h; y++) {
      im.getRGB(0, y, w, 1, row, 0, w);
      double[] mean = new double[3];
      for (int rgb : row) {
        for (int c = 0; c < 3; c++) mean[c] += rgb >> 16 - 8 * c & 255;
      }
      for (int c = 0; c < 3; c++) sums[y + 1][c] = sums[y][c] + mean[c] / w;
    }
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    int reach = Math.max(1, h / 8);
    int[] paper = {
      ProgressStyle.CARD.getRed(), ProgressStyle.CARD.getGreen(), ProgressStyle.CARD.getBlue()
    };
    // a little unevenness, or the slow change of tone would show as bands
    int grain = 7;
    for (int y = 0; y < h; y++) {
      int from = Math.max(0, y - reach);
      int to = Math.min(h, y + reach + 1);
      for (int x = 0; x < w; x++) {
        grain = grain * 1103515245 + 12345;
        double speck = (grain >>> 16 & 0xff) / 85.0 - 1;
        int rgb = 0;
        for (int c = 0; c < 3; c++) {
          double own = (sums[to][c] - sums[from][c]) / (to - from);
          double v = own + (paper[c] - own) * 0.62 + speck;
          rgb = rgb << 8 | (int) Math.max(0, Math.min(255, v));
        }
        row[x] = rgb;
      }
      out.setRGB(0, y, w, 1, row, 0, w);
    }
    return out;
  }
}
