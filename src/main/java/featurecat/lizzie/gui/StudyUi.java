package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The look of the study tools and drills: the dark surfaces of the sidebar, one road-sign typeface
 * at a few large sizes, the board's own wood as the one accent, and no decoration.
 */
final class StudyUi {
  static final Color SURFACE = ExplorerTheme.SURFACE;
  static final Color RAISED = XianjingStyle.room(new Color(0x2F, 0x32, 0x36));
  static final Color LINE = XianjingStyle.room(new Color(0x3A, 0x3E, 0x44));
  static final Color TEXT = new Color(0xF1, 0xF0, 0xEC);
  static final Color MUTED = XianjingStyle.room(new Color(0xA6, 0xAA, 0xB0));

  /** Kaya: the main action and whatever the eye should go to. */
  static final Color WOOD = new Color(0xE3, 0xB5, 0x64);

  static final Color ON_WOOD = new Color(0x2A, 0x20, 0x10);
  static final Color GREEN = new Color(0x7C, 0xC0, 0x8E);
  static final Color RED = new Color(0xE8, 0x82, 0x6E);

  /** Rings and crosses on the board's wood, where the other colours are lost. */
  static final Color MARK = new Color(0xA8, 0x22, 0x18);

  static final Color QUIET = new Color(0x8E, 0x9B, 0xAE);

  /** The sizes text comes in. */
  static final int SMALL = 16;

  static final int BODY = 18;
  static final int LARGE = 22;
  static final int TITLE = 30;
  static final int HUGE = 54;

  static final int PAD = 20;
  static final int ARC = 8;

  private static final Map<String, Font> FONTS = new ConcurrentHashMap<>();
  private static Font medium;
  private static Font bold;

  static {
    medium = load("BarlowSemiCondensed-Medium.ttf");
    bold = load("BarlowSemiCondensed-Bold.ttf");
  }

  private StudyUi() {}

  private static Font load(String name) {
    try (InputStream in = StudyUi.class.getResourceAsStream("/fonts/" + name)) {
      return in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in);
    } catch (IOException | FontFormatException e) {
      return null;
    }
  }

  /** The typeface for {@code text}; the system's own for scripts it does not cover. */
  static Font font(String text, boolean strong, int size) {
    Font base = strong ? bold : medium;
    String value = text == null ? "" : text;
    if (base != null && base.canDisplayUpTo(value) < 0) {
      return FONTS.computeIfAbsent((strong ? "b" : "m") + size, k -> base.deriveFont((float) size));
    }
    // The other scripts run larger at the same size.
    int other = Math.max(12, Math.round(size * 0.92f));
    if (FONTS.size() > 512) FONTS.clear();
    return FONTS.computeIfAbsent(
        (strong ? "B" : "M") + other + ':' + value,
        k -> HumanSlTrainingStyle.fontForText(value, strong ? Font.BOLD : Font.PLAIN, other));
  }

  static void smooth(Graphics2D g) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    g.setRenderingHint(
        RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
  }

  static Color alpha(Color color, double share) {
    int alpha = (int) Math.round(255 * Math.max(0, Math.min(1, share)));
    return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
  }

  static Color mix(Color a, Color b, double t) {
    return new Color(
        (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
        (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
        (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
  }

  /** {@code text} broken into lines of at most {@code width}: at spaces, or between CJK letters. */
  static List<String> wrap(FontMetrics metrics, String text, int width) {
    List<String> lines = new ArrayList<>();
    for (String paragraph : text.split("\n", -1)) {
      StringBuilder line = new StringBuilder();
      int from = 0;
      while (from < paragraph.length()) {
        int to = breakAfter(paragraph, from);
        String piece = paragraph.substring(from, to);
        if (line.length() > 0 && metrics.stringWidth((line + piece).stripTrailing()) > width) {
          lines.add(line.toString().stripTrailing());
          line.setLength(0);
          piece = piece.stripLeading();
        }
        line.append(piece);
        from = to;
      }
      lines.add(line.toString().stripTrailing());
    }
    return lines;
  }

  /** The end of the piece starting at {@code from} that may not be broken. */
  private static int breakAfter(String text, int from) {
    int i = from;
    while (i < text.length()) {
      char c = text.charAt(i++);
      if (c == ' ') break;
      boolean wide = wide(c);
      boolean nextWide = i < text.length() && wide(text.charAt(i));
      if ((wide || nextWide) && i < text.length() && !closing(text.charAt(i)) && !opening(c)) break;
    }
    return i;
  }

  private static boolean wide(char c) {
    return c >= 0x2e80 && c <= 0x9fff || c >= 0xf900 && c <= 0xfaff || c >= 0xff00 && c <= 0xff60;
  }

  private static boolean closing(char c) {
    return "，。、；：！？）》」』”’…,.;:!?)%".indexOf(c) >= 0;
  }

  private static boolean opening(char c) {
    return "（《「『“‘(".indexOf(c) >= 0;
  }

  /** {@code text} cut to {@code width}, with an ellipsis when it was longer. */
  static String fit(FontMetrics metrics, String text, int width) {
    if (metrics.stringWidth(text) <= width) return text;
    int end = text.length();
    while (end > 0 && metrics.stringWidth(text.substring(0, end) + "\u2026") > width) end--;
    return text.substring(0, end).stripTrailing() + "\u2026";
  }

  /** The text in one line, or two where it is too long; what does not fit there ends in dots. */
  static List<String> fitTwo(FontMetrics metrics, String text, int width) {
    List<String> lines = wrap(metrics, text, width);
    if (lines.size() < 2) return List.of(fit(metrics, text, width));
    String rest = text.substring(lines.get(0).length()).strip();
    return List.of(fit(metrics, lines.get(0), width), fit(metrics, rest, width));
  }

  /** The baseline that centres text of {@code metrics} on {@code middle}. */
  static float baseline(FontMetrics metrics, float middle) {
    return middle + (metrics.getAscent() - metrics.getDescent()) / 2f;
  }

  /** Points as a player says them: one decimal, a real minus sign. */
  static String points(double points) {
    double rounded = Math.round(points * 10) / 10.0;
    String number = String.format(java.util.Locale.ROOT, "%.1f", Math.abs(rounded));
    return (rounded < 0 ? "\u2212" : rounded > 0 ? "+" : "") + number;
  }
}
