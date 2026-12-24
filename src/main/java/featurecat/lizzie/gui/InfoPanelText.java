package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.math.BigDecimal;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

/** The labelled figures of the game panel above the win-rate bar: "吻合度 54.4", "贴目 7.5". */
final class InfoPanelText {
  static final Color SECONDARY_TEXT = new Color(0xD0, 0xD4, 0xDA);
  private static final float MIN_CAPTION_SIZE = 9f;
  private static final float MIN_TURN_SIZE = 10f;

  private InfoPanelText() {}

  static String captures(ResourceBundle strings, int stones) {
    return format(strings, "LizzieFrame.info.captures", String.valueOf(stones));
  }

  static String accuracy(ResourceBundle strings, double percent) {
    return format(
        strings, "LizzieFrame.info.accuracy", String.format(Locale.ENGLISH, "%.1f", percent));
  }

  /** Komi as set, without trailing zeros: "7.5", "7", "6.25". */
  static String komi(ResourceBundle strings, double komi) {
    String value = BigDecimal.valueOf(komi).stripTrailingZeros().toPlainString();
    return format(strings, "LizzieFrame.info.komi", value);
  }

  static String turn(ResourceBundle strings, boolean blackToPlay) {
    return strings.getString(
        blackToPlay ? "LizzieFrame.info.blackToPlay" : "LizzieFrame.info.whiteToPlay");
  }

  /**
   * Draws the engine status dot, green while it analyses and red otherwise, and after it the side
   * to move unless {@code turn} is null, together centred on ({@code centerX}, {@code centerY}) and
   * at most {@code room} wide: the side to move is set smaller to fit, and left out when even the
   * smallest size would not fit, so it never runs into the stones or the figures beside it.
   */
  static void drawStatusAndTurn(
      Graphics2D g,
      Font font,
      int centerX,
      int centerY,
      int dot,
      boolean analysing,
      String turn,
      int room) {
    int gap = Math.max(4, dot / 2 + 1);
    Font kerned = turn == null ? null : fitWidth(g, font, turn, room - dot - gap);
    if (kerned == null) turn = null;
    FontMetrics metrics = turn == null ? null : g.getFontMetrics(kerned);
    int textWidth = turn == null ? 0 : metrics.stringWidth(turn);
    int left = centerX - (dot + (turn == null ? 0 : gap) + textWidth) / 2;
    g.setColor(analysing ? Color.GREEN : Color.RED);
    g.fillOval(left, centerY - dot / 2, dot, dot);
    if (turn == null) return;
    g.setFont(kerned);
    g.setColor(XianjingStyle.softText(SECONDARY_TEXT));
    int baseline = centerY + (metrics.getAscent() - metrics.getDescent()) / 2;
    g.drawString(turn, left + dot + gap, baseline);
  }

  /**
   * The two lines between the stones of the full panel: the move number (or the rules caption) and
   * under it the engine dot with the side to move. They are centred together on the stones, which
   * keeps the lower line above the accuracy row instead of on top of it. {@code turnFits} is false
   * when the stones are too small to hold both lines; then only the dot is drawn.
   */
  record MiddleLines(int captionBaseline, int turnCenterY, boolean turnFits) {
    /**
     * The two lines centred on the stones, which fill a band {@code band} high from {@code top}.
     */
    static MiddleLines centredOn(int top, int band, FontMetrics caption, FontMetrics turn) {
      int upper = caption.getAscent() - caption.getDescent();
      int lower = turn.getAscent() - turn.getDescent();
      int descent = turn.getDescent();
      // A line's height apart where the band has room, never closer than 4 px.
      int gap = Math.max(4, Math.min(lower, (band - upper - lower - descent) / 2));
      int height = upper + gap + lower + descent;
      // Centred, but moved up when the descenders of the lower line would leave the band.
      int y =
          Math.max(top, Math.min(top + band / 2 - (upper + gap + lower) / 2, top + band - height));
      return new MiddleLines(y + upper, y + upper + gap + lower / 2, height <= band);
    }

    /** {@code turn} when both lines fit between the stones, else null (the dot only). */
    String fitting(String turn) {
      return turnFits ? turn : null;
    }
  }

  /**
   * The font of the rules caption, which sits between the two stones at the top of a panel {@code
   * width} wide: the panel font, made smaller when the caption would reach the larger stone, {@code
   * stone} wide (the caption is centred between them). It keeps kerning, so the digits of
   * "中国规则2027" are drawn.
   */
  static Font captionFont(Graphics2D g, Font panelFont, String caption, int width, int stone) {
    int size = panelFont.getSize();
    int room = width / 2 - stone - 8;
    Font font = FittedFont.fit(g, panelFont, Font.PLAIN, caption, size, room, size);
    // fit rounds the size, which can leave the caption a few pixels too wide.
    while (font.getSize2D() > MIN_CAPTION_SIZE
        && g.getFontMetrics(font).stringWidth(caption) > room) {
      font = font.deriveFont(font.getSize2D() - 1f);
    }
    return font.getSize2D() < MIN_CAPTION_SIZE ? font.deriveFont(MIN_CAPTION_SIZE) : font;
  }

  /** {@code font} with kerning, made smaller down to 10 pt until {@code text} fits; else null. */
  private static Font fitWidth(Graphics2D g, Font font, String text, int room) {
    Font fitted = FittedFont.withKerning(font);
    while (g.getFontMetrics(fitted).stringWidth(text) > room) {
      if (fitted.getSize2D() - 1f < MIN_TURN_SIZE) return null;
      fitted = fitted.deriveFont(fitted.getSize2D() - 1f);
    }
    return fitted;
  }

  private static String format(ResourceBundle strings, String key, String value) {
    return MessageFormat.format(strings.getString(key), value);
  }
}
