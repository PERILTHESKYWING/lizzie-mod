package featurecat.lizzie.gui;

import featurecat.lizzie.util.FallbackFonts;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/**
 * The look of the progress window: a Go room at night. Warm near-black surfaces, big plain numbers,
 * misty mountains outside, wood for what is the player's own, vermilion only for seals.
 */
final class ProgressStyle {
  static final Color SIDE = new Color(0x1E, 0x1C, 0x19);
  static final Color GROUND = new Color(0x26, 0x23, 0x20);
  static final Color CARD = new Color(0x31, 0x2D, 0x29);
  static final Color LIP = new Color(0x1A, 0x18, 0x16);
  static final Color RAISED = new Color(0x3D, 0x38, 0x33);
  static final Color LINE = new Color(0x48, 0x43, 0x3C);
  static final Color TEXT = new Color(0xF4, 0xF1, 0xEA);
  static final Color MUTED = new Color(0xB4, 0xAD, 0xA2);
  static final Color WOOD = StudyUi.WOOD;
  static final Color UP = new Color(0x95, 0xBF, 0x5C);
  static final Color DOWN = new Color(0xE2, 0x6D, 0x60);
  static final Color INK = new Color(0x12, 0x10, 0x0E);
  static final Color SEAL = new Color(0xB8, 0x36, 0x26);
  static final Color BRUSH = new Color(0x24, 0x1B, 0x12);

  static final int SMALL = 16;
  static final int BODY = 18;
  static final int HEAD = 24;
  static final int BIG = 40;
  static final int GIANT = 72;

  static final int PAD = 28;
  static final int ARC = 10;

  private static final Font SEAL_FONT = load("ZenAntique-Seals.ttf");
  private static final Font PLATE_FONT = load("YujiSyuku-Plates.ttf");

  /** Brush writing for Chinese names: the 3,755 most used characters. */
  private static final class NameFont {
    static final Font FONT = load("MaShanZheng-Names.ttf");
  }

  private static final Map<String, SoftReference<BufferedImage>> PICTURES =
      new ConcurrentHashMap<>();

  private ProgressStyle() {}

  private static Font load(String name) {
    try (InputStream in = ProgressStyle.class.getResourceAsStream("/fonts/" + name)) {
      return in == null
          ? new Font(Font.SERIF, Font.BOLD, 1)
          : Font.createFont(Font.TRUETYPE_FONT, in);
    } catch (IOException | FontFormatException e) {
      return new Font(Font.SERIF, Font.BOLD, 1);
    }
  }

  /** The face the seals are cut in. */
  static Font seal(float size) {
    return SEAL_FONT.deriveFont(size);
  }

  /** Brush writing for a name plate; a Kai face of the system for characters ours do not have. */
  static Font plate(String text, float size) {
    if (PLATE_FONT.canDisplayUpTo(text) < 0) return PLATE_FONT.deriveFont(size);
    if (NameFont.FONT.canDisplayUpTo(text) < 0) return NameFont.FONT.deriveFont(size);
    for (String family : KaiFaces.FOUND) {
      Font f = new Font(family, Font.BOLD, 1);
      if (f.canDisplayUpTo(text) < 0) return f.deriveFont(size);
    }
    return FallbackFonts.of("Serif", Font.BOLD, Math.round(size));
  }

  /** The brush-like Chinese faces systems ship, looked up once and only when needed. */
  private static final class KaiFaces {
    static final List<String> FOUND = find();

    private static List<String> find() {
      Set<String> have =
          new HashSet<>(
              Arrays.asList(
                  GraphicsEnvironment.getLocalGraphicsEnvironment()
                      .getAvailableFontFamilyNames(Locale.ROOT)));
      return List.of(
              "KaiTi",
              "Kaiti SC",
              "Kaiti TC",
              "STKaiti",
              "DFKai-SB",
              "BiauKai",
              "UD Digi Kyokasho NK-R",
              "HGSeikaishotaiPRO",
              "YuKyokasho",
              "Yu Mincho",
              "SimSun",
              "Songti SC",
              "Batang",
              "Noto Serif CJK SC",
              "Noto Serif CJK JP")
          .stream()
          .filter(have::contains)
          .toList();
    }
  }

  static BufferedImage picture(String name) {
    SoftReference<BufferedImage> kept = PICTURES.get(name);
    BufferedImage image = kept == null ? null : kept.get();
    if (image != null) return image;
    try (InputStream in =
        ProgressStyle.class.getResourceAsStream("/assets/progress/" + name + ".jpg")) {
      image = in == null ? null : ImageIO.read(in);
    } catch (IOException e) {
      image = null;
    }
    if (image == null) {
      image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = image.createGraphics();
      g.setColor(GROUND);
      g.fillRect(0, 0, 8, 8);
      g.dispose();
    }
    PICTURES.put(name, new SoftReference<>(image));
    return image;
  }

  /**
   * Draws a picture so that it covers the area, keeping its shape.
   *
   * @param across which part shows when it is too wide, 0 the left to 1 the right
   * @param down which part shows when it is too high, 0 the top to 1 the bottom
   */
  static void cover(
      Graphics2D g, BufferedImage im, double x, double y, double w, double h, double across,
      double down) {
    double scale = Math.max(w / im.getWidth(), h / im.getHeight());
    double dx = x - (im.getWidth() * scale - w) * across;
    double dy = y - (im.getHeight() * scale - h) * down;
    Shape clip = g.getClip();
    g.clip(new java.awt.geom.Rectangle2D.Double(x, y, w, h));
    Object old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    AffineTransform at = AffineTransform.getTranslateInstance(dx, dy);
    at.scale(scale, scale);
    g.drawImage(im, at, null);
    if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
    g.setClip(clip);
  }

  /** A card: one flat surface on a darker lip. */
  static void card(Graphics2D g, double x, double y, double w, double h, Color face) {
    g.setColor(LIP);
    g.fill(new RoundRectangle2D.Double(x, y + 4, w, h, 2 * ARC, 2 * ARC));
    g.setColor(face);
    g.fill(new RoundRectangle2D.Double(x, y, w, h, 2 * ARC, 2 * ARC));
  }

  /** Text with its baseline at y; returns its width. */
  static float text(
      Graphics2D g, String text, boolean strong, int size, Color color, double x, double y) {
    g.setFont(StudyUi.font(text, strong, size));
    g.setColor(color);
    g.drawString(text, (float) x, (float) y);
    return (float) g.getFontMetrics().getStringBounds(text, g).getWidth();
  }

  static void right(
      Graphics2D g, String text, boolean strong, int size, Color color, double x, double y) {
    text(g, text, strong, size, color, x - width(g, text, strong, size), y);
  }

  static void centred(
      Graphics2D g, String text, boolean strong, int size, Color color, double x, double y) {
    text(g, text, strong, size, color, x - width(g, text, strong, size) / 2, y);
  }

  static float width(Graphics2D g, String text, boolean strong, int size) {
    FontMetrics fm = g.getFontMetrics(StudyUi.font(text, strong, size));
    return (float) fm.getStringBounds(text, g).getWidth();
  }

  /** Text cut to a width. */
  static float fitted(
      Graphics2D g,
      String text,
      boolean strong,
      int size,
      Color color,
      double x,
      double y,
      double room) {
    FontMetrics fm = g.getFontMetrics(StudyUi.font(text, strong, size));
    return text(g, StudyUi.fit(fm, text, (int) room), strong, size, color, x, y);
  }

  /** Several lines; returns the y after the last one. */
  static double lines(
      Graphics2D g, String text, boolean strong, int size, Color color, double x, double y,
      double room) {
    FontMetrics fm = g.getFontMetrics(StudyUi.font(text, strong, size));
    double at = y;
    for (String line : StudyUi.wrap(fm, text, (int) room)) {
      text(g, line, strong, size, color, x, at);
      at += size * 1.4;
    }
    return at;
  }

  /** A Go stone as it lies on a board, lit from the window at the upper left. */
  static void stone(Graphics2D g, double cx, double cy, double r, boolean black) {
    g.setColor(new Color(0, 0, 0, 90));
    g.fill(new Ellipse2D.Double(cx - r + r * 0.08, cy - r + r * 0.16, 2 * r, 2 * r));
    Color light = black ? new Color(0x5E, 0x5B, 0x57) : new Color(0xFB, 0xF9, 0xF3);
    Color edge = black ? new Color(0x14, 0x13, 0x12) : new Color(0xC6, 0xC1, 0xB5);
    g.setPaint(
        new RadialGradientPaint(
            (float) (cx - r * 0.35),
            (float) (cy - r * 0.4),
            (float) (r * 1.45),
            new float[] {0f, black ? 0.55f : 0.6f, 1f},
            new Color[] {light, black ? new Color(0x26, 0x25, 0x23) : new Color(0xEE, 0xEA, 0xE0), edge}));
    g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
  }

  /**
   * A seal: two characters cut out of a worn vermilion square.
   *
   * @param ink how much ink is on it, from 0 (nothing) to 1
   */
  static void seal(
      Graphics2D g, String characters, double x, double y, double size, double ink) {
    SealImages.draw(g, characters, x, y, size, ink);
  }

  /** The place where a seal will be, pressed into the paper without ink. */
  static void blindSeal(
      Graphics2D g, String characters, double x, double y, double size, Color color) {
    g.setColor(color);
    g.setStroke(new BasicStroke((float) Math.max(1.2, size * 0.022)));
    g.draw(new RoundRectangle2D.Double(x, y, size, size, size * 0.14, size * 0.14));
    glyphs(g, characters, x, y, size, color);
  }

  /** Two characters one under the other, read from the top, as on a narrow seal. */
  private static void glyphs(
      Graphics2D g, String characters, double x, double y, double size, Color color) {
    int n = Math.max(1, characters.length());
    float fs = (float) (size * (n == 1 ? 0.78 : 0.47));
    g.setFont(seal(fs));
    g.setColor(color);
    FontMetrics fm = g.getFontMetrics();
    for (int i = 0; i < characters.length(); i++) {
      String c = characters.substring(i, i + 1);
      var box = g.getFont().createGlyphVector(g.getFontRenderContext(), c).getVisualBounds();
      double cy = y + size * (n == 1 ? 0.5 : 0.275 + 0.45 * i);
      g.drawString(
          c, (float) (x + size / 2 - box.getCenterX()), (float) (cy - box.getCenterY()));
    }
  }

  /** Seals drawn once per size: the worn edge takes a while. */
  private static final class SealImages {
    private static final Map<String, BufferedImage> KEPT = new ConcurrentHashMap<>();

    static void draw(
        Graphics2D g, String characters, double x, double y, double size, double ink) {
      double scale = Math.max(1, g.getTransform().getScaleX());
      int px = (int) Math.ceil(size * scale);
      if (KEPT.size() > 160) KEPT.clear();
      BufferedImage im = KEPT.computeIfAbsent(characters + px, k -> cut(characters, px));
      java.awt.Composite old = g.getComposite();
      g.setComposite(
          java.awt.AlphaComposite.getInstance(
              java.awt.AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, ink))));
      g.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      AffineTransform at = AffineTransform.getTranslateInstance(x, y);
      at.scale(size / px, size / px);
      g.drawImage(im, at, null);
      g.setComposite(old);
    }

    private static BufferedImage cut(String characters, int px) {
      BufferedImage im = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = im.createGraphics();
      StudyUi.smooth(g);
      Random random = new Random(characters.hashCode() * 31L + 7);
      random.nextInt();
      // a hand-cut square: the sides are not quite straight
      Path2D.Double edge = new Path2D.Double();
      double m = px * 0.03;
      int steps = 14;
      for (int side = 0; side < 4; side++) {
        for (int i = 0; i < steps; i++) {
          double t = i / (double) steps;
          double wobble = m + px * 0.012 * random.nextGaussian();
          double corner = Math.min(t, 1 - t) < 0.04 ? px * 0.03 : 0;
          double a = m + t * (px - 2 * m);
          double b = wobble + corner;
          double ex = side == 0 ? a : side == 1 ? px - b : side == 2 ? px - a : b;
          double ey = side == 0 ? b : side == 1 ? a : side == 2 ? px - b : px - a;
          if (side == 0 && i == 0) edge.moveTo(ex, ey);
          else edge.lineTo(ex, ey);
        }
      }
      edge.closePath();
      g.setColor(SEAL);
      g.fill(edge);
      g.setComposite(java.awt.AlphaComposite.DstOut);
      double in = px * 0.05;
      glyphs(g, characters, in, in, px - 2 * in, Color.BLACK);
      g.dispose();
      wear(im, random);
      return im;
    }

    /** Ink never lies evenly: thin spots and a few bare specks. */
    private static void wear(BufferedImage im, Random random) {
      int n = im.getWidth();
      int cells = 9;
      double[][] field = new double[cells + 2][cells + 2];
      for (double[] row : field) for (int i = 0; i < row.length; i++) row[i] = random.nextGaussian();
      for (int y = 0; y < n; y++) {
        for (int x = 0; x < n; x++) {
          int argb = im.getRGB(x, y);
          int a = argb >>> 24;
          if (a == 0) continue;
          double fx = x * cells / (double) n;
          double fy = y * cells / (double) n;
          int ix = (int) fx;
          int iy = (int) fy;
          double tx = fx - ix;
          double ty = fy - iy;
          double v =
              (field[iy][ix] * (1 - tx) + field[iy][ix + 1] * tx) * (1 - ty)
                  + (field[iy + 1][ix] * (1 - tx) + field[iy + 1][ix + 1] * tx) * ty;
          double keep = 0.93 + 0.05 * v + 0.05 * random.nextGaussian();
          if (random.nextInt(260) == 0 || v < -1.9 && random.nextInt(3) == 0) keep *= 0.25;
          int alpha = (int) Math.max(0, Math.min(255, a * Math.min(1, keep)));
          im.setRGB(x, y, alpha << 24 | argb & 0xffffff);
        }
      }
    }
  }
}
