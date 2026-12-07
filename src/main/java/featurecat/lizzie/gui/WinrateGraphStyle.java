package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Stroke;

/** The look of the winrate graph's curves, area fill, value labels and current-move markers. */
final class WinrateGraphStyle {
  /** Backdrop behind a value label, so the number reads clearly over curves and grid lines. */
  static final Color LABEL_BACKDROP = new Color(14, 15, 18, 205);

  /** Hairline around a value label's backdrop, so its edge shows over dark curves too. */
  static final Color LABEL_EDGE = new Color(255, 255, 255, 42);

  private WinrateGraphStyle() {}

  /** A curve stroke with round ends and joins, so segments meet without notches or gaps. */
  static Stroke curve(float width) {
    return new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
  }

  /**
   * The area between the curve and the 50% line: clear at the line and strongest at the far edge of
   * the plot, so big leads read as deep colour and the curve itself stays the sharpest thing.
   */
  static Paint areaFill(Color fill, double baselineY, double edgeY) {
    if (Math.abs(edgeY - baselineY) < 1) return fill;
    int alpha = fill.getAlpha();
    Color strong =
        new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), Math.min(255, alpha * 2));
    Color faint = new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), alpha / 4);
    return new GradientPaint(0f, (float) baselineY, faint, 0f, (float) edgeY, strong);
  }

  /**
   * Draws {@code text} with its baseline at ({@code x}, {@code baselineY}) on a rounded backdrop
   * the size of the text box plus a small margin, in the text colour set on {@code g}.
   */
  static void label(Graphics2D g, String text, int x, int baselineY) {
    FontMetrics metrics = g.getFontMetrics();
    int padX = 3;
    int padY = 1;
    int width = metrics.stringWidth(text) + padX * 2;
    int height = metrics.getAscent() + metrics.getDescent() + padY * 2;
    Color textColor = g.getColor();
    Object antialiasing = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    int top = baselineY - metrics.getAscent() - padY;
    g.setColor(LABEL_BACKDROP);
    g.fillRoundRect(x - padX, top, width, height, height / 2, height / 2);
    g.setColor(LABEL_EDGE);
    g.drawRoundRect(x - padX, top, width - 1, height - 1, height / 2, height / 2);
    g.setColor(textColor);
    g.drawString(text, x, baselineY);
    if (antialiasing != null) g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
  }

  /** A soft light around a marker, in the marker's colour, kept small so labels stay clear. */
  static void markerGlow(Graphics2D g, int centerX, int centerY, int radius, Color color) {
    int glow = (int) Math.round(radius * 2.3);
    Paint previous = g.getPaint();
    Color inner = new Color(color.getRed(), color.getGreen(), color.getBlue(), 92);
    Color clear = new Color(color.getRed(), color.getGreen(), color.getBlue(), 0);
    g.setPaint(
        new RadialGradientPaint(
            centerX,
            centerY,
            glow,
            new float[] {0f, 1f},
            new Color[] {inner, clear},
            MultipleGradientPaint.CycleMethod.NO_CYCLE));
    g.fillOval(centerX - glow, centerY - glow, glow * 2, glow * 2);
    g.setPaint(previous);
  }
}
