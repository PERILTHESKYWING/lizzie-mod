package featurecat.lizzie.gui;

import featurecat.lizzie.house.House;
import featurecat.lizzie.house.Houses;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/**
 * The embroidered crests of the four houses, and their colours. They lie side by side in {@code
 * crests.jpg} in the order of {@link House}, with their outlines in {@code crests-mask.png}.
 */
final class HouseCrest {
  /** The height of a crest for a width of one. */
  static final double TALL = 1.15;

  private static final double PALE = 0.3;

  private static final Map<String, BufferedImage> KEPT = new ConcurrentHashMap<>();
  private static SoftReference<Sheet> sheet = new SoftReference<>(null);

  private record Sheet(BufferedImage colours, BufferedImage outlines) {}

  private HouseCrest() {}

  /** The colour of the cloth. */
  static Color colour(House house) {
    return switch (house) {
      case WIND -> new Color(0x1F, 0x72, 0x84);
      case FOREST -> new Color(0x1E, 0x6B, 0x4B);
      case FIRE -> new Color(0xA3, 0x26, 0x3B);
      case MOUNTAIN -> new Color(0x5D, 0x59, 0x7C);
    };
  }

  /** The key of a house's words. */
  static String key(House house) {
    return "houses." + house.name().toLowerCase(Locale.ROOT);
  }

  static void paint(Graphics2D g, House house, double x, double y, double w) {
    paint(g, house, x, y, w, 1);
  }

  /**
   * The crest beside somebody's name: a pale one while their games fit another house just as well.
   * The player's own house is settled.
   */
  static void beside(
      Graphics2D g, Houses houses, Houses.Member member, double x, double y, double w) {
    paint(g, member.house(), x, y, w, 1, isPale(houses, member));
  }

  static boolean isPale(Houses houses, Houses.Member member) {
    return !member.isSure() && !member.id().equals(houses.me());
  }

  /** The shield nobody has filled in yet. */
  static void blank(Graphics2D g, double x, double y, double w, double turned) {
    paint(g, null, x, y, w, turned);
  }

  /**
   * A crest, or the blank shield for null.
   *
   * @param turned how much of its width shows while it turns around, from 0 to 1
   */
  static void paint(Graphics2D g, House house, double x, double y, double w, double turned) {
    paint(g, house, x, y, w, turned, false);
  }

  private static void paint(
      Graphics2D g, House house, double x, double y, double w, double turned, boolean pale) {
    double scale = Math.max(1, g.getTransform().getScaleX());
    int px = Math.max(8, (int) Math.round(w * scale));
    if (KEPT.size() > 200) KEPT.clear();
    String key = house + "-" + px + (pale ? "-pale" : "");
    BufferedImage im = KEPT.computeIfAbsent(key, k -> make(house, px, pale ? PALE : 1));
    double shown = w * Math.max(0, Math.min(1, turned));
    if (shown < 0.5) return;
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    java.awt.geom.AffineTransform at =
        java.awt.geom.AffineTransform.getTranslateInstance(x + (w - shown) / 2, y);
    at.scale(shown / im.getWidth(), w * TALL / im.getHeight());
    g.drawImage(im, at, null);
  }

  /** A crest at a size, clear outside its outline. */
  private static BufferedImage make(House house, int px, double strength) {
    Sheet all = sheet();
    int cell = all.colours.getWidth() / House.values().length;
    int tall = all.colours.getHeight();
    int x = house == null ? 0 : house.ordinal() * cell;
    int w = Math.min(cell, px);
    int h = Math.min(tall, Math.max(1, (int) Math.round(px * TALL)));
    BufferedImage crest = AreaScaler.scale(all.colours.getSubimage(x, 0, cell, tall), w, h);
    int[] points = crest.getRGB(0, 0, w, h, null, 0, w);
    int[] outline =
        AreaScaler.scale(all.outlines.getSubimage(x, 0, cell, tall), w, h)
            .getRGB(0, 0, w, h, null, 0, w);
    int blank = ProgressStyle.LINE.getRGB();
    for (int i = 0; i < points.length; i++) {
      int inside = (int) Math.round(strength * (outline[i] & 255));
      points[i] = inside << 24 | (house == null ? blank : points[i]) & 0xffffff;
    }
    crest.getRaster().setDataElements(0, 0, w, h, points);
    return crest;
  }

  private static synchronized Sheet sheet() {
    Sheet all = sheet.get();
    if (all != null) return all;
    try (InputStream colours = open("crests.jpg");
        InputStream outlines = open("crests-mask.png")) {
      all = new Sheet(ImageIO.read(colours), ImageIO.read(outlines));
    } catch (IOException | IllegalArgumentException e) {
      // no pictures: the names beside them still say which house it is
      BufferedImage none =
          new BufferedImage(House.values().length * 8, 9, BufferedImage.TYPE_INT_ARGB);
      all = new Sheet(none, none);
    }
    sheet = new SoftReference<>(all);
    return all;
  }

  private static InputStream open(String name) {
    return HouseCrest.class.getResourceAsStream("/assets/progress/" + name);
  }
}
