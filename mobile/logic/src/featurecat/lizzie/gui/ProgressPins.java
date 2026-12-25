package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Feat;
import featurecat.lizzie.progress.Title;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * The enamel pins, in place of the desktop's class of that name. A phone has not the memory for the
 * whole sheet in its points, so a pin is cut out when it is first wanted, and the light of a pale
 * one is measured on a small copy.
 */
final class ProgressPins {
  private static final int COLUMNS = 9;

  /** Room around a pin for its shadow, as a share of its size. */
  private static final double AROUND = 0.08;

  /** How light a badge that is not earned is on the whole, from 0 to 1. */
  private static final double PALE = 0.66;

  /** The side of the small copy. */
  private static final int SMALL = 40;

  /** A pin that moves is stretched from one of these sizes. */
  private static final int STEP = 24;

  private static final int MOST = 90;

  private static final Map<String, BufferedImage> KEPT = new HashMap<>();
  private static BufferedImage sheet;
  private static BufferedImage outlines;

  private ProgressPins() {}

  static void badge(Graphics2D g, Feat f, boolean earned, double x, double y, double size) {
    draw(g, f.ordinal(), earned, x, y, size, size, 1);
  }

  static void crest(Graphics2D g, Title t, boolean reached, double x, double y, double size) {
    draw(g, Feat.values().length + t.ordinal(), reached, x, y, size, size, 1);
  }

  static void badge(
      Graphics2D g, Feat f, double x, double y, double size, double usual, double shown) {
    draw(g, f.ordinal(), true, x, y, size, usual, shown);
  }

  static void crest(Graphics2D g, Title t, double x, double y, double size, double usual) {
    draw(g, Feat.values().length + t.ordinal(), true, x, y, size, usual, 1);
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
    if (size <= 0 || shown <= 0 || !g.sees(x, y, size, size)) return;
    double scale = Math.max(1, g.getTransform().getScaleY());
    int px = (int) Math.ceil(usual * scale / STEP) * STEP;
    BufferedImage pin = pin(index, coloured, px);
    if (pin == null) return;
    Composite before = g.getComposite();
    if (shown < 1) {
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) shown));
    }
    double around = size * AROUND;
    g.drawImage(pin, x - around, y - around, size + 2 * around, size + 2 * around);
    g.setComposite(before);
  }

  private static BufferedImage pin(int index, boolean coloured, int px) {
    String key = index + (coloured ? "c" : "p") + px;
    BufferedImage kept = KEPT.get(key);
    if (kept != null) return kept;
    if (sheet == null) sheet = open("pins.jpg");
    if (outlines == null) outlines = open("pins-mask.png");
    if (sheet == null || outlines == null) return null;
    if (KEPT.size() >= MOST) KEPT.clear();
    BufferedImage made = make(index, coloured, px);
    KEPT.put(key, made);
    return made;
  }

  private static BufferedImage make(int index, boolean coloured, int px) {
    BufferedImage pin = cut(index, px);
    if (!coloured) paint(pin, pale(cut(index, SMALL)));
    int around = (int) Math.ceil(px * AROUND);
    int side = px + 2 * around;
    BufferedImage im = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics();
    if (coloured) g.shadow(new Color(0x3A, 0x2C, 0x12, 87), px / 72.0, px / 36.0, px / 24.0);
    g.drawImage(pin, around, around, px, px, null);
    g.dispose();
    return im;
  }

  /** One pin of the sheet at a size, clear outside its outline. */
  private static BufferedImage cut(int index, int px) {
    int cell = sheet.getWidth() / COLUMNS;
    int x = index % COLUMNS * cell;
    int y = index / COLUMNS * cell;
    BufferedImage pin = copy(sheet.getSubimage(x, y, cell, cell), px);
    int[] colours = pin.getRGB(0, 0, px, px, null, 0, px);
    int[] outline =
        copy(outlines.getSubimage(x, y, cell, cell), px).getRGB(0, 0, px, px, null, 0, px);
    for (int i = 0; i < colours.length; i++) {
      colours[i] = (outline[i] & 255) << 24 | colours[i] & 0xffffff;
    }
    pin.getRaster().setDataElements(0, 0, px, px, colours);
    return pin;
  }

  private static BufferedImage copy(BufferedImage of, int px) {
    BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.drawImage(of, 0, 0, px, px, null);
    g.dispose();
    return out;
  }

  /** The pale colour for every light a picture has, see the desktop's class. */
  private static int[] pale(BufferedImage small) {
    int[] points = small.getRGB(0, 0, SMALL, SMALL, null, 0, SMALL);
    double[] lights =
        Arrays.stream(points)
            .filter(p -> p >>> 24 > 200)
            .mapToDouble(ProgressPins::light)
            .sorted()
            .toArray();
    if (lights.length == 0) lights = new double[] {0, 255};
    double dark = lights[lights.length / 25];
    double bright = lights[lights.length - 1 - lights.length / 12];
    double low = 0.15;
    double high = 3;
    for (int i = 0; i < 14; i++) {
      double middle = (low + high) / 2;
      double sum = 0;
      for (double l : lights) sum += Math.pow(share(l, dark, bright), middle);
      if (sum > PALE * lights.length) low = middle;
      else high = middle;
    }
    int[] pale = new int[256];
    Color from = new Color(0xAE, 0xA5, 0x8C);
    Color to = new Color(0xFA, 0xF6, 0xEA);
    for (int i = 0; i < 256; i++) {
      double at = Math.pow(share(i, dark, bright), (low + high) / 2);
      pale[i] = StudyUi.mix(from, to, at).getRGB() & 0xffffff;
    }
    return pale;
  }

  private static void paint(BufferedImage pin, int[] pale) {
    int px = pin.getWidth();
    int[] points = pin.getRGB(0, 0, px, px, null, 0, px);
    for (int i = 0; i < points.length; i++) {
      points[i] = points[i] & 0xff000000 | pale[(int) light(points[i])];
    }
    WritableRaster raster = pin.getRaster();
    raster.setDataElements(0, 0, px, px, points);
  }

  private static double light(int p) {
    return 0.35 * (p >> 16 & 255) + 0.5 * (p >> 8 & 255) + 0.15 * (p & 255);
  }

  private static double share(double light, double dark, double bright) {
    return Math.max(0, Math.min(1, (light - dark) / Math.max(1, bright - dark)));
  }

  private static BufferedImage open(String name) {
    try {
      String path = "/assets/progress/" + name;
      return ImageIO.read(new ByteArrayInputStream(path.getBytes(StandardCharsets.UTF_8)));
    } catch (IOException e) {
      return null;
    }
  }
}
