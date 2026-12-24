package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Map;

/** Draws wooden name plates: cypress with brush writing, or black lacquer for the grades. */
final class ProgressPlates {
  private static final int STRIPS = 4;

  /** Boards on the picture; the last one is too grey to use. */
  private static final int PIECES = 5;

  /** What a plate is on the wall. */
  enum Kind {
    /** The name of a grade: black lacquer with light characters. */
    GRADE,
    PLAYER,
    /** The one the player passes next: a brass rim. */
    NEXT,
    /** The player's own, with their seal at the foot. */
    MINE
  }

  private ProgressPlates() {}

  /**
   * A name plate. Names in Chinese characters, kana or hangul are written from top to bottom, other
   * names lie on their side as on a book's spine.
   *
   * @param grain picks the piece of wood
   */
  static void paint(
      Graphics2D g,
      String name,
      int grain,
      double x,
      double y,
      double w,
      double h,
      Kind kind) {
    boolean lacquer = kind == Kind.GRADE;
    boolean mine = kind == Kind.MINE;
    Shape body = new RoundRectangle2D.Double(x, y, w, h, 3, 3);
    // the player's own plate hangs in front of the others
    double off = mine ? 7 : 4;
    g.setColor(new Color(0, 0, 0, 110));
    g.fill(new RoundRectangle2D.Double(x + off / 2, y + off, w, h, 4, 4));
    if (lacquer) {
      g.setColor(new Color(0x17, 0x13, 0x11));
      g.fill(body);
      g.setColor(new Color(0x3B, 0x33, 0x2C));
      g.fill(new Rectangle2D.Double(x + 1, y, w - 2, 1.5));
    } else {
      wood(g, grain, x, y, w, h);
      g.setColor(new Color(255, 255, 255, 60));
      g.fill(new Rectangle2D.Double(x + 1, y, w - 2, 1.2));
      g.setColor(new Color(60, 36, 10, 70));
      g.fill(new Rectangle2D.Double(x + 1, y + h - 1.6, w - 2, 1.6));
      g.fill(new Rectangle2D.Double(x + w - 1.2, y, 1.2, h));
    }
    if (kind == Kind.NEXT) {
      g.setColor(ProgressStyle.WOOD);
      g.setStroke(new java.awt.BasicStroke(2.6f));
      g.draw(new RoundRectangle2D.Double(x - 2.5, y - 1, w + 5, h + 3.5, 5, 5));
    }
    double s = w * 0.7;
    double foot = mine ? s + 10 : 0;
    write(
        g,
        name,
        x,
        y + h * 0.045,
        w,
        h * 0.91 - foot,
        lacquer
            ? new Color(0xDD, 0xC2, 0x86)
            : ProgressStyle.BRUSH);
    if (mine) {
      ProgressStyle.seal(g, "棋", x + (w - s) / 2, y + h - s - w * 0.15, s, 1);
    }
  }

  /**
   * The sign of a league: black lacquer with gold characters, as over the door of a hall.
   *
   * @param lit how much of its gold is on it, from 0 (still to be reached) to 1
   * @param here the player's own league, with a gold rim
   */
  static void plaque(
      Graphics2D g, String words, double x, double y, double w, double lit, boolean here) {
    double h = w * 1.42;
    double arc = w * 0.12;
    g.setColor(new Color(0, 0, 0, 90));
    g.fill(new RoundRectangle2D.Double(x + w * .03, y + w * .06, w, h, arc, arc));
    g.setColor(StudyUi.mix(new Color(0x2C, 0x28, 0x23), new Color(0x15, 0x11, 0x0E), lit));
    g.fill(new RoundRectangle2D.Double(x, y, w, h, arc, arc));
    Color gold = StudyUi.mix(new Color(0x7D, 0x76, 0x69), new Color(0xE6, 0xBE, 0x6C), lit);
    g.setColor(here ? gold : StudyUi.alpha(gold, 0.45));
    double in = w * 0.055;
    g.setStroke(new java.awt.BasicStroke((float) (here ? w * 0.035 : Math.max(1, w * 0.02))));
    g.draw(new RoundRectangle2D.Double(x + in, y + in, w - 2 * in, h - 2 * in, arc * .7, arc * .7));
    double size = w * 0.54;
    g.setFont(ProgressStyle.plate(words, (float) size));
    g.setColor(gold);
    for (int i = 0; i < words.length(); i++) {
      String c = words.substring(i, i + 1);
      Rectangle2D box =
          g.getFont().createGlyphVector(g.getFontRenderContext(), c).getVisualBounds();
      double cy = y + h * (words.length() == 1 ? 0.5 : 0.295 + 0.41 * i);
      g.drawString(c, (float) (x + w / 2 - box.getCenterX()), (float) (cy - box.getCenterY()));
    }
  }

  private static void wood(Graphics2D g, int grain, double x, double y, double w, double h) {
    BufferedImage all = ProgressStyle.picture("plates");
    int strip = Math.floorMod(grain * 31 + 7, STRIPS);
    int sw = all.getWidth() / PIECES;
    if (sw < 4) {
      g.setColor(ProgressStyle.WOOD);
      g.fill(new Rectangle2D.Double(x, y, w, h));
      return;
    }
    boolean turned = (Math.floorMod(grain, 11) & 1) == 1;
    BufferedImage piece = all.getSubimage(strip * sw + 2, 0, sw - 4, all.getHeight());
    AffineTransform at = AffineTransform.getTranslateInstance(x, y + (turned ? h : 0));
    at.scale(w / piece.getWidth(), (turned ? -h : h) / piece.getHeight());
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(piece, at, null);
    // no two boards have the same colour
    int tone = Math.floorMod(grain * 17, 22);
    g.setColor(new Color(70, 40, 8, tone));
    g.fill(new Rectangle2D.Double(x, y, w, h));
  }

  private static void write(
      Graphics2D g, String name, double x, double y, double w, double h, Color ink) {
    g.setColor(ink);
    if (upright(name)) {
      int n = name.codePointCount(0, name.length());
      double size = Math.min(w * 0.74, h / (n * 1.04));
      g.setFont(ProgressStyle.plate(name, (float) size));
      FontMetrics fm = g.getFontMetrics();
      double step = n <= 1 ? 0 : Math.min(size * 1.42, (h - size) / (n - 1));
      double used = step * (n - 1);
      // short names sit a little above the middle, as they are written
      double first = y + Math.min((h - used) / 2, size * 1.0);
      if (n == 1) first = y + h / 2;
      int k = 0;
      for (int i = 0; i < name.length(); ) {
        int cp = name.codePointAt(i);
        String c = new String(Character.toChars(cp));
        Rectangle2D box =
            g.getFont().createGlyphVector(g.getFontRenderContext(), c).getVisualBounds();
        float cx = (float) (x + w / 2 - fm.stringWidth(c) / 2.0);
        double cy = first + step * k;
        double offset = box.isEmpty() ? 0 : (fm.getAscent() - fm.getDescent()) / 2.0;
        g.drawString(c, cx, (float) (cy + offset));
        i += c.length();
        k++;
      }
      return;
    }
    double size = w * 0.80;
    g.setFont(close(ProgressStyle.plate(name, (float) size)));
    double wide = g.getFontMetrics().getStringBounds(name, g).getWidth();
    if (wide > h) {
      size = Math.max(w * 0.42, size * h / wide);
      g.setFont(close(ProgressStyle.plate(name, (float) size)));
    }
    FontMetrics fm = g.getFontMetrics();
    String shown = StudyUi.fit(fm, name, (int) h);
    AffineTransform old = g.getTransform();
    double start = Math.min(w * 0.18, Math.max(0, (h - fm.stringWidth(shown)) / 2));
    g.translate(x + w / 2, y + start);
    g.rotate(Math.PI / 2);
    // centred on the small letters, which is where the eye puts a name on its side
    Rectangle2D low =
        g.getFont().createGlyphVector(g.getFontRenderContext(), "xon").getVisualBounds();
    g.drawString(shown, 0f, (float) -low.getCenterY());
    g.setTransform(old);
  }

  /** Letters and digits closer together than the face sets them among Chinese characters. */
  private static Font close(Font font) {
    return font.deriveFont(Map.of(TextAttribute.TRACKING, -0.1f));
  }

  /** Whether a name is written from top to bottom. */
  static boolean upright(String name) {
    int wide = 0;
    int other = 0;
    for (int i = 0; i < name.length(); i++) {
      char c = name.charAt(i);
      if (c >= 0x2E80 && c <= 0x9FFF || c >= 0xAC00 && c <= 0xD7A3 || c >= 0xF900 && c <= 0xFAFF) {
        wide++;
      } else if (!Character.isDigit(c)) {
        other++;
      }
    }
    return wide > 0 && other <= wide;
  }
}
