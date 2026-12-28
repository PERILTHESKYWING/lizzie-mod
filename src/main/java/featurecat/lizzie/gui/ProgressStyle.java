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
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;
import javax.imageio.ImageIO;

/**
 * The look of the progress window: a clear morning in the hills. Paintings in soft greens, cards of
 * warm white paper with dark ink, a deep green list on the left, and enamel for what was earned.
 */
final class ProgressStyle {
  static final Color SIDE = new Color(0x26, 0x4C, 0x3D);
  static final Color SIDE_OVER = new Color(0x2F, 0x59, 0x48);
  static final Color SIDE_ON = new Color(0x39, 0x69, 0x55);
  static final Color SIDE_TEXT = new Color(0xFB, 0xF8, 0xEC);
  static final Color SIDE_MUTED = new Color(0xC6, 0xD8, 0xCB);

  static final Color GROUND = new Color(0xF4, 0xEF, 0xDF);
  static final Color CARD = new Color(0xFF, 0xFD, 0xF6);

  /** The edge a card stands on. */
  static final Color LIP = new Color(0xDF, 0xD6, 0xBE);

  /** What the mouse is on, and the player's own row. */
  static final Color RAISED = new Color(0xFD, 0xF1, 0xCF);

  static final Color LINE = new Color(0xDD, 0xD5, 0xBF);
  static final Color TRACK = new Color(0xEA, 0xE3, 0xD1);
  static final Color TEXT = new Color(0x2A, 0x2A, 0x25);
  static final Color MUTED = new Color(0x66, 0x62, 0x56);

  /** Gold as a surface, and dark enough to write with. */
  static final Color GOLD = new Color(0xE9, 0xAE, 0x35);

  static final Color HONEY = new Color(0x8D, 0x5E, 0x06);

  static final Color UP = new Color(0x1F, 0x7A, 0x4B);
  static final Color DOWN = new Color(0xC2, 0x3D, 0x28);
  static final Color JADE = new Color(0x2F, 0x94, 0x68);
  static final Color BLUE = new Color(0x3F, 0x82, 0xB8);

  /** The nearest hill. */
  static final Color HILL = new Color(0x2B, 0x78, 0x55);

  static final Color BRUSH = new Color(0x24, 0x1B, 0x12);

  static final int SMALL = 16;
  static final int BODY = 18;
  static final int HEAD = 24;
  static final int BIG = 40;
  static final int GIANT = 72;

  static final int PAD = 28;
  static final int ARC = 14;

  private static final Font PLATE_FONT = load("YujiSyuku-Plates.ttf");

  /** Brush writing for Chinese names: the most used characters and those seen in names. */
  private static final class NameFont {
    static final Font FONT = load("MaShanZheng-Names.ttf");
  }

  private static final Map<String, SoftReference<BufferedImage>> PICTURES =
      new ConcurrentHashMap<>();

  /** Thai has no spaces between words; its own rules know where they end. */
  private static final Locale THAI = Locale.forLanguageTag("th");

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
      Graphics2D g,
      BufferedImage im,
      double x,
      double y,
      double w,
      double h,
      double across,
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

  /** A card: a sheet of thick paper, its edge a little darker. */
  static void card(Graphics2D g, double x, double y, double w, double h, Color face) {
    g.setColor(LIP);
    g.fill(new RoundRectangle2D.Double(x, y + 3, w, h, 2 * ARC, 2 * ARC));
    g.setColor(face);
    g.fill(new RoundRectangle2D.Double(x, y, w, h, 2 * ARC, 2 * ARC));
  }

  /** Text with its baseline at y; returns its width. */
  static float text(
      Graphics2D g, String text, boolean strong, int size, Color color, double x, double y) {
    g.setColor(color);
    float at = 0;
    for (String part : parts(text)) {
      g.setFont(StudyUi.font(part, strong, size));
      g.drawString(part, (float) x + at, (float) y);
      at += width(g.getFontMetrics(), part, g);
    }
    return at;
  }

  /**
   * The text in stretches of one script each, so that one Chinese name does not take the whole line
   * out of the window's typeface.
   */
  static List<String> parts(String text) {
    List<String> parts = new ArrayList<>();
    int from = 0;
    boolean before = false;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      boolean other = c == ' ' ? before : c >= 0x370 && (c < 0x2000 || c > 0x206F);
      if (i > 0 && other != before) {
        parts.add(text.substring(from, i));
        from = i;
      }
      before = other;
    }
    parts.add(text.substring(from));
    return parts;
  }

  private static float width(FontMetrics fm, String text, Graphics2D g) {
    return (float) fm.getStringBounds(text, g).getWidth();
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
    float sum = 0;
    for (String part : parts(text)) {
      sum += width(g.getFontMetrics(StudyUi.font(part, strong, size)), part, g);
    }
    return sum;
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
    return text(g, cut(g, text, strong, size, room), strong, size, color, x, y);
  }

  /** The text, or its start and an ellipsis when it is wider than the room. */
  static String cut(Graphics2D g, String text, boolean strong, int size, double room) {
    String shown = text;
    int end = text.length();
    while (end > 0 && width(g, shown, strong, size) > room) {
      shown = text.substring(0, --end).stripTrailing() + "\u2026";
    }
    return shown;
  }

  /** Several lines; returns the y after the last one. */
  static double lines(
      Graphics2D g,
      String text,
      boolean strong,
      int size,
      Color color,
      double x,
      double y,
      double room) {
    double at = y;
    for (String line : wrap(text, part -> width(g, part, strong, size), room)) {
      text(g, line, strong, size, color, x, at);
      at += size * 1.4;
    }
    return at;
  }

  /** The text in lines no wider than the room, broken where its language allows it. */
  static List<String> wrap(String text, ToDoubleFunction<String> width, double room) {
    List<String> lines = new ArrayList<>();
    boolean thai = text.chars().anyMatch(c -> c >= 0x0E00 && c <= 0x0E7F);
    BreakIterator breaks = BreakIterator.getLineInstance(thai ? THAI : Locale.ROOT);
    breaks.setText(text);
    String line = "";
    int from = 0;
    for (int to = breaks.next(); to != BreakIterator.DONE; to = breaks.next()) {
      String piece = text.substring(from, to);
      from = to;
      if (width.applyAsDouble((line + piece).stripTrailing()) <= room) {
        line += piece;
        continue;
      }
      if (!line.isBlank()) lines.add(line.stripTrailing());
      line = piece;
      // a stretch no language rule breaks, such as Thai without its dictionary
      while (width.applyAsDouble(line.stripTrailing()) > room && line.length() > 1) {
        int end = line.length() - 1;
        while (end > 1 && width.applyAsDouble(line.substring(0, end)) > room) end--;
        while (end > 1 && belongsTogether(line.charAt(end - 1), line.charAt(end))) end--;
        lines.add(line.substring(0, end));
        line = line.substring(end);
      }
    }
    if (!line.isBlank()) lines.add(line.stripTrailing());
    return lines;
  }

  /** A mark stays with its letter, and a Thai vowel written first with the letter after it. */
  private static boolean belongsTogether(char before, char after) {
    return Character.getType(after) == Character.NON_SPACING_MARK
        || before >= '\u0E40' && before <= '\u0E44';
  }

  /** A Go stone as it lies on a board, lit from the window at the upper left. */
  static void stone(Graphics2D g, double cx, double cy, double r, boolean black) {
    g.setColor(new Color(0x3A, 0x2C, 0x12, 80));
    g.fill(new Ellipse2D.Double(cx - r + r * 0.08, cy - r + r * 0.16, 2 * r, 2 * r));
    Color light = black ? new Color(0x5E, 0x5B, 0x57) : new Color(0xFB, 0xF9, 0xF3);
    Color edge = black ? new Color(0x14, 0x13, 0x12) : new Color(0xC6, 0xC1, 0xB5);
    g.setPaint(
        new RadialGradientPaint(
            (float) (cx - r * 0.35),
            (float) (cy - r * 0.4),
            (float) (r * 1.45),
            new float[] {0f, black ? 0.55f : 0.6f, 1f},
            new Color[] {
              light, black ? new Color(0x26, 0x25, 0x23) : new Color(0xEE, 0xEA, 0xE0), edge
            }));
    g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    if (black) return;
    // white on white paper needs an edge
    g.setColor(new Color(0x9E, 0x95, 0x80, 150));
    g.setStroke(new BasicStroke((float) Math.max(0.8, r * 0.05)));
    g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
  }
}
