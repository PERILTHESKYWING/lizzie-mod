package featurecat.lizzie.gui;

import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Colours, fonts and small drawings of Grill Me: green hills in warm mist behind flat cards of
 * green lacquer, paper-white text in a font with the stroke of a brush, big numbers, and colour
 * only where it says how an answer went. Every icon is drawn here, in one flat colour.
 */
final class GrillMeStyle {
  /** Behind the cards while the painting is missing. */
  static final Color BACKGROUND = XianjingStyle.LACQUER;

  // Cards: nearly solid, so no ridge or tree of the painting runs through the text.
  static final Color CARD = new Color(44, 65, 55, 248);
  static final Color CARD_HOVER = new Color(57, 81, 69, 252);
  static final Color CARD_PRESSED = new Color(67, 94, 80, 252);
  static final Color CARD_EDGE = new Color(246, 243, 232, 38);
  static final Color TRACK = new Color(246, 243, 232, 46);
  static final Color TEXT = XianjingStyle.PAPER;
  static final Color MUTED = XianjingStyle.PAPER_SOFT;

  /** Marks and numbers on a rating's colour. */
  static final Color ON_COLOR = new Color(24, 32, 27);

  /** The main actions, under {@link #TEXT}. */
  static final Color JADE = XianjingStyle.JADE;

  static final Color JADE_HOVER = XianjingStyle.JADE_HOVER;
  static final Color JADE_PRESSED = XianjingStyle.JADE_PRESSED;

  /** What is going on now, and the engine's move. */
  static final Color ACCENT = XianjingStyle.CELADON;

  /** Points. */
  static final Color GOLD = XianjingStyle.BRASS;

  /** Streaks: an ember. */
  static final Color FLAME = new Color(250, 150, 88);

  static final Color CHECKING = new Color(176, 184, 170);
  // Ratings: each reads as text on a card and carries ON_COLOR marks.
  static final Color PERFECT = new Color(122, 224, 186);
  static final Color GREAT = new Color(166, 220, 122);
  static final Color GOOD = new Color(230, 216, 112);
  static final Color BETTER = new Color(250, 188, 104);
  static final Color MISS = new Color(250, 142, 118);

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
        return GOOD;
      case PARTIAL:
        return BETTER;
      case MISSED:
        return MISS;
      case SKIPPED:
        return CHECKING;
      case PENDING:
      default:
        return TRACK;
    }
  }

  static void smooth(Graphics2D g) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    g.setRenderingHint(
        RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
  }

  /** The corner radius of cards and buttons. */
  static final int ARC = 10;

  /** The width of the band a rating draws down its card's edge. */
  static final int BAND = 5;

  /** A flat card with a hairline edge. */
  static void paintCard(Graphics2D g, int x, int y, int width, int height, Color fill) {
    g.setColor(fill);
    g.fillRoundRect(x, y, width, height, ARC, ARC);
    g.setColor(CARD_EDGE);
    g.setStroke(new BasicStroke(1f));
    g.drawRoundRect(x, y, width - 1, height - 1, ARC, ARC);
  }

  /** A card with {@code rating} as a band down its left edge. */
  static void paintRatedCard(
      Graphics2D g, int x, int y, int width, int height, Color fill, Color rating) {
    paintCard(g, x, y, width, height, fill);
    java.awt.Shape clip = g.getClip();
    g.clipRect(x, y, BAND, height);
    g.setColor(rating);
    g.fillRoundRect(x, y, BAND * 4, height, ARC, ARC);
    g.setClip(clip);
  }

  /** A gear: the settings button's icon. */
  static void paintGear(Graphics2D g, float cx, float cy, float radius, Color color) {
    java.awt.geom.Area gear = new java.awt.geom.Area(circleShape(cx, cy, radius * 0.72f));
    for (int i = 0; i < 8; i++) {
      double angle = i * Math.PI / 4;
      java.awt.geom.AffineTransform turn =
          java.awt.geom.AffineTransform.getRotateInstance(angle, cx, cy);
      java.awt.geom.Area tooth =
          new java.awt.geom.Area(
              new java.awt.geom.RoundRectangle2D.Float(
                  cx - radius * 0.2f, cy - radius, radius * 0.4f, radius * 0.5f, 3, 3));
      tooth.transform(turn);
      gear.add(tooth);
    }
    gear.subtract(new java.awt.geom.Area(circleShape(cx, cy, radius * 0.32f)));
    g.setColor(color);
    g.fill(gear);
  }

  private static java.awt.Shape circleShape(float cx, float cy, float r) {
    return new java.awt.geom.Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r);
  }

  /** A cross of two round strokes, for close buttons and the game's move. */
  static void paintCross(Graphics2D g, float cx, float cy, float arm, float width, Color color) {
    g.setColor(color);
    g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new java.awt.geom.Line2D.Float(cx - arm, cy - arm, cx + arm, cy + arm));
    g.draw(new java.awt.geom.Line2D.Float(cx - arm, cy + arm, cx + arm, cy - arm));
  }

  /** A chevron pointing right. */
  static void paintChevron(Graphics2D g, float cx, float cy, float size, Color color) {
    g.setColor(color);
    g.setStroke(new BasicStroke(size / 3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    Path2D path = new Path2D.Float();
    path.moveTo(cx - size * 0.3f, cy - size * 0.55f);
    path.lineTo(cx + size * 0.3f, cy);
    path.lineTo(cx - size * 0.3f, cy + size * 0.55f);
    g.draw(path);
  }

  /** A tick, for the solved counter. */
  static void paintTick(Graphics2D g, float cx, float cy, float radius, Color color) {
    g.setColor(color);
    g.setStroke(new BasicStroke(radius / 3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    Path2D tick = new Path2D.Float();
    tick.moveTo(cx - radius * 0.8f, cy + radius * 0.05f);
    tick.lineTo(cx - radius * 0.2f, cy + radius * 0.62f);
    tick.lineTo(cx + radius * 0.85f, cy - radius * 0.6f);
    g.draw(tick);
  }

  /**
   * An enso, the circle of one brush stroke, around a perfect move: {@code drawn} from 0 to 1 is
   * how much of it the brush has made. It starts full of ink and runs dry before it closes.
   */
  static void paintEnso(
      Graphics2D g, double cx, double cy, double radius, double drawn, Color ink) {
    g.setColor(ink);
    int steps = 72;
    int shown = (int) Math.round(steps * Math.max(0, Math.min(1, drawn)));
    for (int i = 0; i < shown; i++) {
      double u = i / (double) steps;
      double width = radius * (0.06 + 0.13 * Math.sin(Math.PI * Math.min(1, u * 1.15 + 0.2)));
      double r = radius + radius * 0.035 * Math.sin(u * 5.2);
      g.setStroke(
          new BasicStroke(
              (float) Math.max(0.8, width), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      double from = Math.toRadians(118 + 334 * u);
      double to = Math.toRadians(118 + 334 * (i + 1) / steps);
      g.draw(
          new java.awt.geom.Line2D.Double(
              cx + r * Math.cos(from),
              cy + r * Math.sin(from),
              cx + r * Math.cos(to),
              cy + r * Math.sin(to)));
    }
  }

  /** The look of the panel's text: Alegreya Sans, a sans with the stroke of a brush. */
  private static final Font BRUSH_BOLD = load("fonts/AlegreyaSans-Bold.ttf");

  private static final Font BRUSH_MEDIUM = load("fonts/AlegreyaSans-Medium.ttf");

  private static Font load(String resource) {
    try (java.io.InputStream in =
        GrillMeStyle.class.getClassLoader().getResourceAsStream(resource)) {
      return in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in);
    } catch (java.awt.FontFormatException | java.io.IOException | RuntimeException failure) {
      return null;
    }
  }

  /** Its letters are small for their size: this much larger, they stand as tall as other fonts'. */
  private static final float BRUSH_SCALE = 1.12f;

  /** The brush font for {@code text} at {@code size}, or null where it lacks a glyph. */
  static Font brushFont(String text, int style, int size) {
    Font base = style == Font.BOLD ? BRUSH_BOLD : BRUSH_MEDIUM;
    if (base == null) {
      return null;
    }
    if (text != null && base.canDisplayUpTo(text) >= 0) {
      return null;
    }
    return base.deriveFont(Font.PLAIN, size * BRUSH_SCALE);
  }

  /**
   * A font that shows {@code text}, cached by script so painting stays cheap. A text with a sign
   * the script's font lacks (a minus beside Chinese, say) gets a font of its own.
   */
  static Font font(String text, int style, int size) {
    Font brush = brushFont(text, style, size);
    if (brush != null) {
      return brush;
    }
    // Text in another script gets the system's font for it, always bold so it stays as heavy.
    style = Font.BOLD;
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

  /** The flame of Grill Me and of the streak counter: one colour, its heart cut out. */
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
    Path2D inner = new Path2D.Float();
    float ih = height * 0.48f;
    float iw = w * 0.46f;
    inner.moveTo(cx, bottom - ih);
    inner.curveTo(
        cx + iw * 0.6f, bottom - ih * 0.55f, cx + iw * 0.55f, bottom, cx, bottom - ih * 0.04f);
    inner.curveTo(cx - iw * 0.55f, bottom, cx - iw * 0.6f, bottom - ih * 0.55f, cx, bottom - ih);
    inner.closePath();
    java.awt.geom.Area flame = new java.awt.geom.Area(outer);
    flame.subtract(new java.awt.geom.Area(inner));
    g.setColor(FLAME);
    g.fill(flame);
  }

  /** A five-pointed star, for points. */
  static void paintStar(Graphics2D g, float cx, float cy, float radius) {
    g.setColor(GOLD);
    g.fill(starShape(cx, cy, radius));
  }

  /** One of a round's three stones: a white one when earned, else the ring where it would lie. */
  static void paintEarnedStone(Graphics2D g, int cx, int cy, int radius, boolean earned) {
    if (earned) {
      paintStone(g, cx, cy, radius, false);
      return;
    }
    g.setColor(XianjingStyle.EDGE);
    g.setStroke(new BasicStroke(2f));
    g.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);
  }

  static Path2D starShape(float cx, float cy, float radius) {
    Path2D star = new Path2D.Float();
    for (int i = 0; i < 10; i++) {
      double angle = Math.PI / 2 + i * Math.PI / 5;
      float r = i % 2 == 0 ? radius : radius * 0.48f;
      float x = cx + (float) (r * Math.cos(angle));
      float y = cy - (float) (r * Math.sin(angle));
      if (i == 0) star.moveTo(x, y);
      else star.lineTo(x, y);
    }
    star.closePath();
    return star;
  }

  /** The icon of a rating: a star, ticks, a tilde or a cross, drawn in a circle. */
  static void paintVerdictIcon(
      Graphics2D g, GrillVerdict verdict, boolean gameMove, int cx, int cy, int radius) {
    Color color = verdictColor(verdict, gameMove);
    paintVerdictIcon(g, verdict, gameMove, cx, cy, radius, color, ON_COLOR);
  }

  /** The icon of a rating with its own colours: {@code fill} for the circle, {@code ink} inside. */
  static void paintVerdictIcon(
      Graphics2D g,
      GrillVerdict verdict,
      boolean gameMove,
      int cx,
      int cy,
      int radius,
      Color fill,
      Color ink) {
    g.setColor(fill);
    g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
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

  /** The size of something being set down, a little closer at first: from 1.3 to 1 over 0..1. */
  static double settle(double t) {
    return 1 + 0.3 * (1 - easeOut(t));
  }

  static double easeOut(double t) {
    double u = 1 - Math.max(0, Math.min(1, t));
    return 1 - u * u * u;
  }
}
