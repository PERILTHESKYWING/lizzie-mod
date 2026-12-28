package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Map;

/**
 * Draws name plates on red cords: light cypress with brush writing, green enamel for the grades,
 * red lacquer for the player.
 */
final class ProgressPlates {
  private static final int STRIPS = 4;

  /** Boards on the picture; the last one is too grey to use. */
  private static final int PIECES = 5;

  private static final Color LACQUER = new Color(0xB4, 0x33, 0x24);
  private static final Color FADED = new Color(0xC6, 0x6E, 0x59);

  /** What a plate is on the wall. */
  enum Kind {
    /** The name of a grade: green enamel with white characters. */
    GRADE,
    PLAYER,
    /** The one the player passes next: a thin red rim. */
    NEXT,
    /** The player's own: red lacquer, with room for the crest of their title at the foot. */
    MINE,
    /** The player of some time ago: the same lacquer, faded, with the month at its foot. */
    PAST
  }

  private ProgressPlates() {}

  /**
   * A name plate. Names in Chinese characters, kana or hangul are written from top to bottom, with
   * the few letters among them, other names lie on their side as on a book's spine.
   *
   * @param grain picks the piece of wood
   */
  static void paint(
      Graphics2D g, String name, int grain, double x, double y, double w, double h, Kind kind) {
    boolean enamel = kind == Kind.GRADE;
    boolean mine = kind == Kind.MINE;
    boolean past = kind == Kind.PAST;
    Shape body = new RoundRectangle2D.Double(x, y, w, h, 6, 6);
    cord(g, x + w / 2, y, ProgressWallPage.HOOK + (mine ? ProgressWallPage.OWN : 0));
    // the player's own plate hangs in front of the others
    double off = mine ? 7 : 4;
    g.setColor(new Color(0x4A, 0x38, 0x16, 70));
    g.fill(new RoundRectangle2D.Double(x + off / 2, y + off, w, h, 6, 6));
    if (enamel || mine || past) {
      g.setColor(past ? new Color(0xDD, 0xC0, 0x8A) : new Color(0xC9, 0x97, 0x36));
      g.fill(body);
      g.setColor(mine ? LACQUER : past ? FADED : ProgressStyle.HILL);
      g.fill(new RoundRectangle2D.Double(x + 2.4, y + 2.4, w - 4.8, h - 4.8, 4, 4));
    } else {
      Shape clip = g.getClip();
      g.clip(body);
      wood(g, grain, x, y, w, h);
      g.setClip(clip);
      g.setColor(new Color(255, 255, 255, 60));
      g.fill(new Rectangle2D.Double(x + 1, y, w - 2, 1.2));
      g.setColor(new Color(60, 36, 10, 70));
      g.fill(new Rectangle2D.Double(x + 1, y + h - 1.6, w - 2, 1.6));
      g.fill(new Rectangle2D.Double(x + w - 1.2, y, 1.2, h));
    }
    if (kind == Kind.NEXT) {
      g.setColor(ProgressStyle.DOWN);
      g.setStroke(new java.awt.BasicStroke(2f));
      g.draw(new RoundRectangle2D.Double(x - 2.5, y - 2.5, w + 5, h + 5, 9, 9));
    }
    // so many characters of a grade would reach down to its name in letters
    boolean full = enamel && name.length() > 3;
    double foot = mine ? w * 0.86 : past ? w * 0.9 : full ? w * 0.5 : 0;
    write(
        g,
        name,
        x,
        y + h * 0.045,
        w,
        h * 0.91 - foot,
        enamel || mine || past ? ProgressStyle.SIDE_TEXT : ProgressStyle.BRUSH);
  }

  /** The cord a plate hangs on, from the rod above it. */
  private static void cord(Graphics2D g, double cx, double y, double length) {
    double rod = y - length;
    Path2D.Double p = new Path2D.Double();
    p.moveTo(cx - 5, y + 1);
    p.lineTo(cx, rod);
    p.lineTo(cx + 5, y + 1);
    g.setColor(new Color(0xC2, 0x3D, 0x28));
    g.setStroke(
        new java.awt.BasicStroke(
            2.2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
    g.draw(p);
  }

  private static void wood(Graphics2D g, int grain, double x, double y, double w, double h) {
    BufferedImage all = ProgressStyle.picture("plates");
    int strip = Math.floorMod(grain * 31 + 7, STRIPS);
    int sw = all.getWidth() / PIECES;
    if (sw < 4) {
      g.setColor(StudyUi.WOOD);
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
    return wide > 0 && (other <= wide || name.length() <= 7);
  }
}
