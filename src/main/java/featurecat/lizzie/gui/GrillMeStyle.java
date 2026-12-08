package featurecat.lizzie.gui;

import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Colours, fonts and small drawings of the Grill Me panel, which sits beside the board. */
final class GrillMeStyle {
  // Warm walnut tones, like a goban's wood in the shade, rather than a plain black panel.
  static final Color BACKGROUND = new Color(0x26, 0x20, 0x1b);
  static final Color SURFACE = new Color(0x31, 0x29, 0x23);
  static final Color RAISED = new Color(0x3d, 0x34, 0x2c);
  static final Color LINE = new Color(0x4d, 0x42, 0x38);
  static final Color TEXT = new Color(0xf7, 0xf1, 0xe9);
  static final Color BODY = new Color(0xe6, 0xdc, 0xd0);
  static final Color MUTED = new Color(0xbc, 0xae, 0x9e);
  static final Color FAINT = new Color(0x92, 0x84, 0x75);
  static final Color SECONDARY_NUMBER = new Color(0xd9, 0xcd, 0xbf);
  static final Color FLAME = new Color(0xff, 0x8a, 0x3d);
  static final Color FLAME_HOT = new Color(0xff, 0xc8, 0x57);
  static final Color CHECKING = new Color(0xb8, 0xc2, 0xbe);
  static final Color PERFECT = new Color(0x5f, 0xd8, 0xc6);
  static final Color GREAT = new Color(0x74, 0xdc, 0x8c);
  static final Color GOOD = new Color(0xb4, 0xdc, 0x6c);
  static final Color BETTER = new Color(0xf2, 0xc1, 0x4e);
  static final Color MISS = new Color(0xff, 0x8a, 0x7f);
  static final Color PENDING = new Color(0x55, 0x4a, 0x40);

  private static final Map<String, Font> FONTS = new HashMap<>();

  private GrillMeStyle() {}

  static Color verdictColor(GrillVerdict verdict, boolean gameMove) {
    if (gameMove) {
      return MISS;
    }
    switch (verdict) {
      case PERFECT:
        return PERFECT;
      case GREAT:
        return GREAT;
      case GOOD:
        return GOOD;
      case BETTER:
        return BETTER;
      case MISS:
      default:
        return MISS;
    }
  }

  static Color outcomeColor(GrillSession.Outcome outcome) {
    switch (outcome) {
      case SOLVED:
        return GREAT;
      case SOLVED_ON_RETRY:
        return PERFECT.darker();
      case PARTIAL:
        return BETTER;
      case MISSED:
        return MISS;
      case SKIPPED:
        return MUTED;
      case PENDING:
      default:
        return PENDING;
    }
  }

  static Color alpha(Color color, int alpha) {
    return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
  }

  static void smooth(Graphics2D g) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    g.setRenderingHint(
        RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
  }

  /** How much of the panel colour lies over the board wood: enough to keep text easy to read. */
  static final float WOOD_TINT = 0.82f;

  /**
   * The panel's surface: the theme's board image scaled to cover {@code width} by {@code height}
   * under the panel colour, so the panel is the board's wood, darkened, and follows the theme.
   */
  static java.awt.image.BufferedImage surface(
      java.awt.image.BufferedImage texture, int width, int height) {
    java.awt.image.BufferedImage image =
        new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      g.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      double scale =
          Math.max(width / (double) texture.getWidth(), height / (double) texture.getHeight());
      int w = (int) Math.ceil(texture.getWidth() * scale);
      int h = (int) Math.ceil(texture.getHeight() * scale);
      g.drawImage(texture, (width - w) / 2, (height - h) / 2, w, h, null);
      g.setComposite(
          java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, WOOD_TINT));
      g.setColor(BACKGROUND);
      g.fillRect(0, 0, width, height);
    } finally {
      g.dispose();
    }
    return image;
  }

  /**
   * A font that shows {@code text}, cached by script so painting stays cheap. A text with a sign
   * the script's font lacks (a minus beside Chinese, say) gets a font of its own.
   */
  static Font font(String text, int style, int size) {
    String key = script(text) + ':' + style + ':' + size;
    Font font = FONTS.get(key);
    if (font == null) {
      font = HumanSlTrainingStyle.fontForText(text, style, size);
      FONTS.put(key, font);
    }
    if (text == null || font.canDisplayUpTo(text) < 0) {
      return font;
    }
    String exactKey = key + ':' + text;
    Font exact = FONTS.get(exactKey);
    if (exact == null) {
      if (FONTS.size() > 256) {
        FONTS.clear();
      }
      exact = HumanSlTrainingStyle.fontForText(text, style, size);
      FONTS.put(exactKey, exact);
    }
    return exact;
  }

  private static String script(String text) {
    if (text != null) {
      for (int i = 0; i < text.length(); i++) {
        char c = text.charAt(i);
        if (c >= 0x0e00 && c <= 0x0e7f) return "th";
        if (c >= 0xac00 && c <= 0xd7af) return "ko";
        if (c >= 0x3040 && c <= 0x30ff) return "ja";
        if (c >= 0x4e00 && c <= 0x9fff || c >= 0x3000 && c <= 0x303f || c >= 0xff00 && c <= 0xffef)
          return "han";
      }
    }
    return "latin";
  }

  /** A run of text in one style, for paragraphs with emphasised words. */
  record Run(String text, Color color, boolean bold) {}

  /** A laid-out line: its runs and their x offsets. */
  record Line(List<Run> runs, List<Integer> offsets, int width) {}

  /** Breaks runs into lines no wider than {@code width}, at spaces or between CJK characters. */
  static List<Line> wrap(Graphics2D g, List<Run> runs, int size, int width) {
    List<Line> lines = new ArrayList<>();
    List<Run> lineRuns = new ArrayList<>();
    List<Integer> offsets = new ArrayList<>();
    int x = 0;
    for (Run run : runs) {
      int style = run.bold() ? Font.BOLD : Font.PLAIN;
      for (String token : tokens(run.text())) {
        // Measured with the font paintLines draws the token in, so mixed scripts never overlap.
        int tokenWidth = g.getFontMetrics(font(token, style, size)).stringWidth(token);
        boolean space = token.isBlank();
        if (x + tokenWidth > width && x > 0 && !space && !closing(token)) {
          Run carried = null;
          if (lineRuns.size() > 1 && opening(lineRuns.get(lineRuns.size() - 1).text())) {
            carried = lineRuns.remove(lineRuns.size() - 1);
            x = offsets.remove(offsets.size() - 1);
          }
          lines.add(new Line(lineRuns, offsets, x));
          lineRuns = new ArrayList<>();
          offsets = new ArrayList<>();
          x = 0;
          if (carried != null) {
            lineRuns.add(carried);
            offsets.add(0);
            x =
                g.getFontMetrics(
                        font(carried.text(), carried.bold() ? Font.BOLD : Font.PLAIN, size))
                    .stringWidth(carried.text());
          }
        }
        if (space && x == 0) {
          continue;
        }
        lineRuns.add(new Run(token, run.color(), run.bold()));
        offsets.add(x);
        x += tokenWidth;
      }
    }
    if (!lineRuns.isEmpty()) {
      lines.add(new Line(lineRuns, offsets, x));
    }
    return lines;
  }

  /** Punctuation that must not start a line, as in Chinese and Japanese typesetting. */
  private static boolean closing(String token) {
    return token.length() == 1 && "。，、．：；？！）」』】》〉…%),.:;!?".indexOf(token.charAt(0)) >= 0;
  }

  /** Punctuation that must not end a line. */
  private static boolean opening(String token) {
    return token.length() == 1 && "（「『【《〈(".indexOf(token.charAt(0)) >= 0;
  }

  private static List<String> tokens(String text) {
    List<String> tokens = new ArrayList<>();
    StringBuilder word = new StringBuilder();
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      boolean cjk = c >= 0x2e80 && c <= 0x9fff || c >= 0xac00 && c <= 0xd7af || c >= 0xff00;
      if (c == ' ' || cjk) {
        if (word.length() > 0) {
          tokens.add(word.toString());
          word.setLength(0);
        }
        tokens.add(String.valueOf(c));
      } else {
        word.append(c);
      }
    }
    if (word.length() > 0) {
      tokens.add(word.toString());
    }
    return tokens;
  }

  /** Paints wrapped lines from the baseline of the first; returns the height used. */
  static int paintLines(Graphics2D g, List<Line> lines, int size, int x, int y, int lineHeight) {
    int baseline = y;
    for (Line line : lines) {
      for (int i = 0; i < line.runs().size(); i++) {
        Run run = line.runs().get(i);
        g.setFont(font(run.text(), run.bold() ? Font.BOLD : Font.PLAIN, size));
        g.setColor(run.color());
        g.drawString(run.text(), x + line.offsets().get(i), baseline);
      }
      baseline += lineHeight;
    }
    return lines.size() * lineHeight;
  }

  /** A stone of the player to move, with a soft highlight like the board's. */
  static void paintStone(Graphics2D g, int cx, int cy, int radius, boolean black) {
    Color base = black ? new Color(0x1b, 0x1d, 0x1f) : new Color(0xf4, 0xf2, 0xec);
    Color light = black ? new Color(0x5a, 0x60, 0x64) : Color.WHITE;
    Color edge = black ? new Color(0x55, 0x5c, 0x5f) : new Color(0xb9, 0xb6, 0xae);
    g.setPaint(
        new RadialGradientPaint(
            cx - radius / 3f,
            cy - radius / 3f,
            radius * 1.4f,
            new float[] {0f, 1f},
            new Color[] {light, base}));
    g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
    g.setColor(edge);
    g.setStroke(new BasicStroke(1f));
    g.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);
  }

  /** The flame of Grill Me and of the streak counter. */
  static void paintFlame(Graphics2D g, float cx, float bottom, float height) {
    float w = height * 0.72f;
    Path2D outer = new Path2D.Float();
    outer.moveTo(cx, bottom - height);
    outer.curveTo(
        cx + w * 0.15f,
        bottom - height * 0.7f,
        cx + w * 0.62f,
        bottom - height * 0.55f,
        cx + w * 0.5f,
        bottom - height * 0.25f);
    outer.curveTo(
        cx + w * 0.42f, bottom, cx - w * 0.42f, bottom, cx - w * 0.5f, bottom - height * 0.25f);
    outer.curveTo(
        cx - w * 0.6f,
        bottom - height * 0.52f,
        cx - w * 0.2f,
        bottom - height * 0.6f,
        cx - w * 0.18f,
        bottom - height * 0.82f);
    outer.curveTo(
        cx - w * 0.02f,
        bottom - height * 0.7f,
        cx + w * 0.02f,
        bottom - height * 0.85f,
        cx,
        bottom - height);
    outer.closePath();
    g.setPaint(new GradientPaint(cx, bottom - height, FLAME_HOT, cx, bottom, FLAME));
    g.fill(outer);
    Path2D inner = new Path2D.Float();
    float ih = height * 0.48f;
    float iw = w * 0.46f;
    inner.moveTo(cx, bottom - ih);
    inner.curveTo(
        cx + iw * 0.6f, bottom - ih * 0.55f, cx + iw * 0.55f, bottom, cx, bottom - ih * 0.04f);
    inner.curveTo(cx - iw * 0.55f, bottom, cx - iw * 0.6f, bottom - ih * 0.55f, cx, bottom - ih);
    inner.closePath();
    g.setColor(new Color(0xff, 0xf1, 0xc2, 230));
    g.fill(inner);
  }

  /** A five-pointed star, filled or as an empty outline. */
  static void paintStar(Graphics2D g, float cx, float cy, float radius, boolean filled) {
    Path2D star = new Path2D.Float();
    for (int i = 0; i < 10; i++) {
      double angle = Math.PI / 2 + i * Math.PI / 5;
      float r = i % 2 == 0 ? radius : radius * 0.45f;
      float x = cx + (float) (r * Math.cos(angle));
      float y = cy - (float) (r * Math.sin(angle));
      if (i == 0) star.moveTo(x, y);
      else star.lineTo(x, y);
    }
    star.closePath();
    if (filled) {
      g.setPaint(new GradientPaint(cx, cy - radius, FLAME_HOT, cx, cy + radius, FLAME));
      g.fill(star);
    } else {
      g.setColor(PENDING);
      g.fill(star);
      g.setColor(LINE.brighter());
      g.setStroke(new BasicStroke(1.2f));
      g.draw(star);
    }
  }

  /** The icon of a rating: a star, ticks, a tilde or a cross, drawn in a circle. */
  static void paintVerdictIcon(
      Graphics2D g, GrillVerdict verdict, boolean gameMove, int cx, int cy, int radius) {
    Color color = verdictColor(verdict, gameMove);
    g.setColor(color);
    g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
    Color ink = new Color(0x10, 0x1a, 0x18);
    g.setColor(ink);
    g.setStroke(
        new BasicStroke(
            Math.max(2f, radius / 4.5f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    float r = radius;
    if (verdict == GrillVerdict.PERFECT && !gameMove) {
      paintInkStar(g, cx, cy + r * 0.04f, r * 0.62f, ink);
    } else if (verdict.solved() && !gameMove) {
      Path2D tick = new Path2D.Float();
      tick.moveTo(cx - r * 0.45f, cy + r * 0.02f);
      tick.lineTo(cx - r * 0.12f, cy + r * 0.34f);
      tick.lineTo(cx + r * 0.48f, cy - r * 0.32f);
      g.draw(tick);
    } else if (verdict == GrillVerdict.BETTER && !gameMove) {
      Path2D tilde = new Path2D.Float();
      tilde.moveTo(cx - r * 0.48f, cy + r * 0.08f);
      tilde.curveTo(
          cx - r * 0.22f,
          cy - r * 0.36f,
          cx + r * 0.02f,
          cy + r * 0.32f,
          cx + r * 0.2f,
          cy - r * 0.04f);
      tilde.curveTo(
          cx + r * 0.32f,
          cy - r * 0.24f,
          cx + r * 0.42f,
          cy - r * 0.18f,
          cx + r * 0.5f,
          cy - r * 0.08f);
      g.draw(tilde);
    } else {
      float a = r * 0.36f;
      g.drawLine(Math.round(cx - a), Math.round(cy - a), Math.round(cx + a), Math.round(cy + a));
      g.drawLine(Math.round(cx - a), Math.round(cy + a), Math.round(cx + a), Math.round(cy - a));
    }
  }

  private static void paintInkStar(Graphics2D g, float cx, float cy, float radius, Color ink) {
    Path2D star = new Path2D.Float();
    for (int i = 0; i < 10; i++) {
      double angle = Math.PI / 2 + i * Math.PI / 5;
      float r = i % 2 == 0 ? radius : radius * 0.45f;
      float x = cx + (float) (r * Math.cos(angle));
      float y = cy - (float) (r * Math.sin(angle));
      if (i == 0) star.moveTo(x, y);
      else star.lineTo(x, y);
    }
    star.closePath();
    g.setColor(ink);
    g.fill(star);
  }

  /** Ease-out back: overshoots a little, for a badge popping in. */
  static double popScale(double t) {
    if (t >= 1) return 1;
    double c1 = 1.70158;
    double c3 = c1 + 1;
    double u = t - 1;
    return 1 + c3 * u * u * u + c1 * u * u;
  }

  static double easeOut(double t) {
    double u = 1 - Math.max(0, Math.min(1, t));
    return 1 - u * u * u;
  }
}
