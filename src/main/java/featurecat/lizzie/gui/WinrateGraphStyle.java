package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;

/** The look of the winrate graph's curves, area fill, value labels and current-move markers. */
final class WinrateGraphStyle {
  /** Backdrop behind a value label, so the number reads clearly over curves and grid lines. */
  static final Color LABEL_BACKDROP = new Color(14, 15, 18, 205);

  /** Hairline around a value label's backdrop, so its edge shows over dark curves too. */
  static final Color LABEL_EDGE = new Color(255, 255, 255, 42);

  private WinrateGraphStyle() {}

  /** Side padding of a label's backdrop. */
  static final int LABEL_PAD = 3;

  /** How far a score label's baseline stays above its point, so the marker does not cover it. */
  static final int SCORE_LABEL_GAP = 8;

  /** Where labels may go in the graph (x, y, width, height): their backdrops stay inside it. */
  static Rectangle labelBounds(int[] graph) {
    return new Rectangle(
        graph[0] + LABEL_PAD + 1, graph[1] + 1, graph[2] - 2 * LABEL_PAD - 2, graph[3] - 2);
  }

  /**
   * What a marker on the current move takes from the labels. It starts at the marker's middle: a
   * label's box ends below its digits, so the digits still stay above the marker.
   */
  static Rectangle markerBox(int x, int y) {
    return new Rectangle(x - 6, y - 1, 12, 8);
  }

  /** A curve stroke with round ends and joins, so segments meet without notches or gaps. */
  static Stroke curve(float width) {
    return new BasicStroke(
        XianjingStyle.curveWidth(width), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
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
   * Draws {@code text} with its baseline at ({@code x}, {@code baselineY}), in the text colour set
   * on {@code g}, over a rounded backdrop the size of the text box. The backdrop goes on the layer
   * under the curves ({@code backdrop}) and the curves already drawn under the label are cleared,
   * so the number reads on a calm patch while the curve layer keeps only lines, markers and text.
   */
  static void label(Graphics2D g, Graphics2D backdrop, String text, int x, int baselineY) {
    if (backdrop != null) {
      FontMetrics metrics = g.getFontMetrics();
      int padX = LABEL_PAD;
      int padY = 1;
      int width = metrics.stringWidth(text) + padX * 2;
      int height = metrics.getAscent() + metrics.getDescent() + padY * 2;
      int top = baselineY - metrics.getAscent() - padY;
      Paint previousPaint = backdrop.getPaint();
      Object antialiasing = backdrop.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
      backdrop.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      backdrop.setColor(XianjingStyle.chip(LABEL_BACKDROP));
      backdrop.fillRoundRect(x - padX, top, width, height, height / 2, height / 2);
      backdrop.setColor(LABEL_EDGE);
      backdrop.drawRoundRect(x - padX, top, width - 1, height - 1, height / 2, height / 2);
      backdrop.setPaint(previousPaint);
      if (antialiasing != null) {
        backdrop.setRenderingHint(RenderingHints.KEY_ANTIALIASING, antialiasing);
      }
      Composite previousComposite = g.getComposite();
      g.setComposite(AlphaComposite.Clear);
      g.fillRoundRect(x - padX, top, width, height, height / 2, height / 2);
      g.setComposite(previousComposite);
    }
    g.drawString(text, x, baselineY);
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
