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
 * Colours, fonts and small drawings of Grill Me: a calm sky of white clouds and porcelain blue,
 * white cards with a soft lip below them, a rounded game font and big numbers. Every icon is drawn
 * here.
 */
final class GrillMeStyle {
  // The sky behind the cards: flat bands, with white clouds drawn over them.
  static final Color BACKGROUND = new Color(0xdc, 0xee, 0xfa);
  static final Color SKY_HIGH = new Color(0xcf, 0xe7, 0xf8);
  static final Color CLOUD = Color.WHITE;
  static final Color CLOUD_FAR = new Color(0xee, 0xf7, 0xfd);
  // White cards and their lip.
  static final Color CARD = Color.WHITE;
  static final Color CARD_HOVER = new Color(0xf6, 0xfb, 0xff);
  static final Color CARD_PRESSED = new Color(0xea, 0xf3, 0xfb);
  static final Color CARD_EDGE = new Color(0xbc, 0xd6, 0xec);
  static final Color TRACK = new Color(0xff, 0xff, 0xff, 170);
  // Ink: a deep celestial blue rather than black.
  static final Color TEXT = new Color(0x1d, 0x36, 0x5c);
  static final Color BODY = new Color(0x2c, 0x4a, 0x72);
  static final Color MUTED = new Color(0x55, 0x74, 0x98);
  static final Color ON_COLOR = Color.WHITE;
  // Porcelain blue for the main actions, gold for scores and stars, a warm flame for streaks.
  static final Color BLUE = new Color(0x2d, 0x63, 0xc8);
  static final Color BLUE_EDGE = new Color(0x1d, 0x47, 0x98);
  static final Color BLUE_HOVER = new Color(0x3a, 0x72, 0xd6);
  static final Color GOLD = new Color(0xf2, 0xb5, 0x3a);
  static final Color GOLD_EDGE = new Color(0xc8, 0x86, 0x14);
  static final Color FLAME = new Color(0xff, 0x8a, 0x3d);
  static final Color FLAME_HOT = new Color(0xff, 0xc4, 0x4f);
  static final Color CHECKING = new Color(0x8f, 0xa8, 0xc6);
  // Ratings: each takes white text at the sizes Grill Me uses.
  static final Color PERFECT = new Color(0x2d, 0x63, 0xc8);
  static final Color GREAT = new Color(0x1f, 0x9a, 0x68);
  static final Color GOOD = new Color(0x5e, 0x9a, 0x36);
  static final Color BETTER = new Color(0x6f, 0x86, 0xab);
  static final Color MISS = new Color(0xd9, 0x50, 0x3c);
  static final Color PENDING = new Color(0xff, 0xff, 0xff, 150);
  static final Color STAR_EMPTY = new Color(0xb4, 0xcf, 0xea);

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
        return PENDING;
    }
  }

  /** The darker lip under a card or button of {@code color}. */
  static Color edge(Color color) {
    if (color.equals(CARD)) {
      return CARD_EDGE;
    }
    if (color.equals(BLUE)) {
      return BLUE_EDGE;
    }
    if (color.equals(GOLD)) {
      return GOLD_EDGE;
    }
    return new Color(
        (int) (color.getRed() * 0.74),
        (int) (color.getGreen() * 0.74),
        (int) (color.getBlue() * 0.74));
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

  /** The lip under each card and button, in pixels. */
  static final int LIP = 4;

  /** The corner radius of cards and buttons. */
  static final int ARC = 14;

  /**
   * A card: a flat {@code fill} with a darker lip below it, like a pressable tile. {@code height}
   * includes the lip.
   */
  static void paintCard(Graphics2D g, int x, int y, int width, int height, Color fill, int lip) {
    g.setColor(edge(fill));
    g.fillRoundRect(x, y, width, height, ARC, ARC);
    g.setColor(fill);
    g.fillRoundRect(x, y, width, height - lip, ARC, ARC);
  }

  /**
   * The panel's sky: flat bands of blue with banks of white clouds along the bottom and a few small
   * clouds high up. Drawn once per size.
   */
  static java.awt.image.BufferedImage sky(int width, int height) {
    java.awt.image.BufferedImage image =
        new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      smooth(g);
      g.setColor(BACKGROUND);
      g.fillRect(0, 0, width, height);
      g.setColor(SKY_HIGH);
      g.fillRect(0, 0, width, Math.min(height, 72));
      paintCloud(g, width * 0.78f, 40, 26, CLOUD_FAR);
      paintCloud(g, width * 0.12f, 30, 16, CLOUD_FAR);
      // Two banks of clouds rest on the bottom edge: a far, paler one and a near, white one.
      float far = height - 70;
      for (float x = -30; x < width + 60; x += 74) {
        paintCloud(g, x, far + (((int) x / 74) % 2 == 0 ? 0 : 14), 46, CLOUD_FAR);
      }
      float near = height - 26;
      for (float x = 10; x < width + 60; x += 92) {
        paintCloud(g, x, near + (((int) x / 92) % 2 == 0 ? 6 : -8), 52, CLOUD);
      }
    } finally {
      g.dispose();
    }
    return image;
  }

  /** A soft cloud of overlapping round puffs on a flat base, {@code size} high, centred on x. */
  static void paintCloud(Graphics2D g, float cx, float baseY, float size, Color color) {
    Path2D cloud = cloudShape(cx, baseY, size);
    g.setColor(color);
    g.fill(cloud);
  }

  static Path2D cloudShape(float cx, float baseY, float size) {
    java.awt.geom.Area area = new java.awt.geom.Area();
    float w = size * 2.4f;
    area.add(
        new java.awt.geom.Area(
            new java.awt.geom.RoundRectangle2D.Float(
                cx - w / 2, baseY - size * 0.46f, w, size * 0.46f, size * 0.46f, size * 0.46f)));
    area.add(circle(cx - w * 0.22f, baseY - size * 0.42f, size * 0.38f));
    area.add(circle(cx + w * 0.02f, baseY - size * 0.6f, size * 0.5f));
    area.add(circle(cx + w * 0.26f, baseY - size * 0.38f, size * 0.34f));
    return new Path2D.Float(area);
  }

  private static java.awt.geom.Area circle(float cx, float cy, float r) {
    return new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
  }

  /** A pill with {@code text} centred in it; returns its width. */
  static int paintPill(
      Graphics2D g, String text, int size, int right, int centerY, Color fill, Color ink) {
    Font font = font(text, Font.BOLD, size);
    java.awt.FontMetrics metrics = g.getFontMetrics(font);
    int width = metrics.stringWidth(text) + size;
    int height = size + 14;
    int x = right - width;
    int y = centerY - height / 2;
    g.setColor(fill);
    g.fillRoundRect(x, y, width, height, height, height);
    g.setFont(font);
    g.setColor(ink);
    g.drawString(text, x + size / 2, y + (height - metrics.getHeight()) / 2 + metrics.getAscent());
    return width;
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

  /** A tick in a filled circle, for the solved counter. */
  static void paintTickBadge(Graphics2D g, float cx, float cy, float radius, Color color) {
    g.setColor(color);
    g.fill(circleShape(cx, cy, radius));
    g.setColor(ON_COLOR);
    g.setStroke(
        new BasicStroke(
            Math.max(2f, radius / 3.6f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    Path2D tick = new Path2D.Float();
    tick.moveTo(cx - radius * 0.45f, cy + radius * 0.02f);
    tick.lineTo(cx - radius * 0.12f, cy + radius * 0.34f);
    tick.lineTo(cx + radius * 0.48f, cy - radius * 0.32f);
    g.draw(tick);
  }

  /** The look of the panel's text: Fredoka, a rounded game font, where it has the glyphs. */
  private static final Font GAME_BOLD = load("fonts/Fredoka-Bold.ttf");

  private static final Font GAME_SEMIBOLD = load("fonts/Fredoka-SemiBold.ttf");

  private static Font load(String resource) {
    try (java.io.InputStream in =
        GrillMeStyle.class.getClassLoader().getResourceAsStream(resource)) {
      return in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in);
    } catch (java.awt.FontFormatException | java.io.IOException | RuntimeException failure) {
      return null;
    }
  }

  /** The game font for {@code text} at {@code size}, or null where it lacks a glyph. */
  static Font gameFont(String text, int style, int size) {
    Font base = style == Font.BOLD ? GAME_BOLD : GAME_SEMIBOLD;
    if (base == null) {
      return null;
    }
    if (text != null && base.canDisplayUpTo(text) >= 0) {
      return null;
    }
    return base.deriveFont(Font.PLAIN, (float) size);
  }

  /**
   * A font that shows {@code text}, cached by script so painting stays cheap. A text with a sign
   * the script's font lacks (a minus beside Chinese, say) gets a font of its own.
   */
  static Font font(String text, int style, int size) {
    Font game = gameFont(text, style, size);
    if (game != null) {
      return game;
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
    g.setColor(FLAME);
    g.fill(outer);
    Path2D inner = new Path2D.Float();
    float ih = height * 0.48f;
    float iw = w * 0.46f;
    inner.moveTo(cx, bottom - ih);
    inner.curveTo(
        cx + iw * 0.6f, bottom - ih * 0.55f, cx + iw * 0.55f, bottom, cx, bottom - ih * 0.04f);
    inner.curveTo(cx - iw * 0.55f, bottom, cx - iw * 0.6f, bottom - ih * 0.55f, cx, bottom - ih);
    inner.closePath();
    g.setColor(FLAME_HOT);
    g.fill(inner);
  }

  /** A five-pointed star: gold on a darker lip when earned, a pale shape when not. */
  static void paintStar(Graphics2D g, float cx, float cy, float radius, boolean filled) {
    Path2D star = starShape(cx, cy, radius);
    if (filled) {
      g.setColor(GOLD_EDGE);
      g.fill(starShape(cx, cy + Math.max(2f, radius / 9f), radius));
      g.setColor(GOLD);
      g.fill(star);
    } else {
      // Not earned: a pale blue star sunk into a white one, so it reads over clouds too.
      g.setColor(Color.WHITE);
      g.fill(starShape(cx, cy + Math.max(2f, radius / 9f), radius));
      g.setColor(STAR_EMPTY);
      g.fill(star);
    }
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
