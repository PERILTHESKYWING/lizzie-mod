package featurecat.lizzie.gui;

import featurecat.lizzie.progress.League;
import featurecat.lizzie.progress.Seal;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/**
 * The enamel pins of the progress window: a round one for every badge, a shield for every league.
 * One that is not earned yet is the same picture pressed into plain paper, without its colours.
 *
 * <p>All of them lie on one sheet, {@code pins.jpg} with its outlines in {@code pins-mask.png}, in
 * the order of {@link Seal} and then of {@link League}.
 */
final class ProgressPins {
  private static final int COLUMNS = 9;

  /** Room around a pin for its shadow, as a share of its size. */
  private static final double AROUND = 0.08;

  private static final Map<String, BufferedImage> KEPT = new ConcurrentHashMap<>();
  private static SoftReference<BufferedImage> sheet = new SoftReference<>(null);

  private ProgressPins() {}

  /** The badge itself, or its place while it is not earned. */
  static void badge(Graphics2D g, Seal s, boolean earned, double x, double y, double size) {
    draw(g, s.ordinal(), earned, x, y, size, size, 1);
  }

  static void crest(Graphics2D g, League l, boolean reached, double x, double y, double size) {
    draw(g, Seal.values().length + l.ordinal(), reached, x, y, size, size, 1);
  }

  /**
   * A badge on the move.
   *
   * @param usual the size it comes to rest at; every other one is stretched from that
   * @param shown how much of it is there, from 0 to 1
   */
  static void badge(
      Graphics2D g, Seal s, double x, double y, double size, double usual, double shown) {
    draw(g, s.ordinal(), true, x, y, size, usual, shown);
  }

  static void crest(Graphics2D g, League l, double x, double y, double size, double usual) {
    draw(g, Seal.values().length + l.ordinal(), true, x, y, size, usual, 1);
  }

  private static void draw(
      Graphics2D g,
      int index,
      boolean coloured,
      double x,
      double y,
      double size,
      double usual,
      double shown) {
    if (size <= 0 || shown <= 0) return;
    double scale = Math.max(1, g.getTransform().getScaleX());
    int px = Math.max(8, (int) Math.round(usual * scale));
    if (KEPT.size() > 220) KEPT.clear();
    BufferedImage im =
        KEPT.computeIfAbsent(index + (coloured ? "c" : "p") + px, k -> make(index, coloured, px));
    Composite before = g.getComposite();
    if (shown < 1) {
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) shown));
    }
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    AffineTransform at = AffineTransform.getTranslateInstance(x - size * AROUND, y - size * AROUND);
    double whole = size * (1 + 2 * AROUND);
    at.scale(whole / im.getWidth(), whole / im.getHeight());
    g.drawImage(im, at, null);
    g.setComposite(before);
  }

  private static BufferedImage make(int index, boolean coloured, int px) {
    BufferedImage all = sheet();
    int cell = all.getWidth() / COLUMNS;
    BufferedImage pin =
        AreaScaler.scale(
            all.getSubimage(index % COLUMNS * cell, index / COLUMNS * cell, cell, cell),
            Math.min(cell, px),
            Math.min(cell, px));
    int around = (int) Math.ceil(px * AROUND);
    BufferedImage im =
        new BufferedImage(px + 2 * around, px + 2 * around, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    if (coloured) {
      g.drawImage(pin, around, around, px, px, null);
      g.dispose();
      return shaded(im, Math.max(1, px / 36));
    }
    g.drawImage(pressed(pin), around, around, px, px, null);
    g.dispose();
    return im;
  }

  /** The picture without colours: paper that is a little lower where the enamel would be dark. */
  private static BufferedImage pressed(BufferedImage pin) {
    BufferedImage out =
        new BufferedImage(pin.getWidth(), pin.getHeight(), BufferedImage.TYPE_INT_ARGB);
    Color low = new Color(0xCF, 0xC6, 0xAF);
    Color high = new Color(0xF6, 0xF1, 0xE3);
    for (int y = 0; y < pin.getHeight(); y++) {
      for (int x = 0; x < pin.getWidth(); x++) {
        int p = pin.getRGB(x, y);
        double light = (0.35 * (p >> 16 & 255) + 0.5 * (p >> 8 & 255) + 0.15 * (p & 255)) / 255.0;
        Color c = StudyUi.mix(low, high, Math.min(1, light * 1.1));
        out.setRGB(x, y, p & 0xff000000 | c.getRGB() & 0xffffff);
      }
    }
    return out;
  }

  /** The same picture with the shadow a pin throws on the paper it is stuck to. */
  private static BufferedImage shaded(BufferedImage pin, int reach) {
    int w = pin.getWidth();
    int h = pin.getHeight();
    int[] pixels = pin.getRGB(0, 0, w, h, null, 0, w);
    double[] dark = new double[w * h];
    for (int i = 0; i < pixels.length; i++) dark[i] = pixels[i] >>> 24;
    for (int pass = 0; pass < 2; pass++)
      dark = blurred(blurred(dark, w, h, reach, 1), w, h, reach, w);
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        int from = (y - reach) * w + Math.max(0, x - reach / 2);
        if (from < 0) continue;
        out.setRGB(x, y, (int) (dark[from] * 0.34) << 24 | 0x3A2C12);
      }
    }
    Graphics2D g = out.createGraphics();
    g.drawImage(pin, 0, 0, null);
    g.dispose();
    return out;
  }

  /** A row ({@code step} 1) or column ({@code step} the width) blur. */
  private static double[] blurred(double[] in, int w, int h, int reach, int step) {
    double[] out = new double[in.length];
    int length = step == 1 ? w : h;
    int lines = step == 1 ? h : w;
    int next = step == 1 ? w : 1;
    for (int line = 0; line < lines; line++) {
      double sum = 0;
      for (int i = -reach; i < length; i++) {
        if (i + reach < length) sum += in[line * next + (i + reach) * step];
        if (i - reach - 1 >= 0) sum -= in[line * next + (i - reach - 1) * step];
        if (i >= 0) out[line * next + i * step] = sum / (2 * reach + 1);
      }
    }
    return out;
  }

  private static synchronized BufferedImage sheet() {
    BufferedImage all = sheet.get();
    if (all != null) return all;
    try (InputStream colours = open("pins.jpg");
        InputStream outlines = open("pins-mask.png")) {
      BufferedImage rgb = ImageIO.read(colours);
      BufferedImage mask = ImageIO.read(outlines);
      int w = rgb.getWidth();
      int h = rgb.getHeight();
      all = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      int[] row = new int[w];
      int[] alpha = new int[w];
      for (int y = 0; y < h; y++) {
        rgb.getRGB(0, y, w, 1, row, 0, w);
        mask.getRaster().getSamples(0, y, w, 1, 0, alpha);
        for (int x = 0; x < w; x++) row[x] = alpha[x] << 24 | row[x] & 0xffffff;
        all.getRaster().setDataElements(0, y, w, 1, row);
      }
    } catch (IOException | IllegalArgumentException e) {
      // no pictures: the names under them still say what they are
      all = new BufferedImage(COLUMNS * 8, 4 * 8, BufferedImage.TYPE_INT_ARGB);
    }
    sheet = new SoftReference<>(all);
    return all;
  }

  private static InputStream open(String name) {
    return ProgressPins.class.getResourceAsStream("/assets/progress/" + name);
  }
}
