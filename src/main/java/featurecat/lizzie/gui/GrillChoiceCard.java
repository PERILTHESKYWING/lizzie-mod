package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JButton;

/**
 * One choice of player on Grill Me's first screen: the stone, the side and name, and how many
 * blunders a round would ask about. Painted by hand, never takes keyboard focus.
 */
final class GrillChoiceCard extends JButton {
  enum Stones {
    BLACK,
    WHITE,
    BOTH
  }

  private final Stones stones;
  private String title = "";
  private String detail = "";

  GrillChoiceCard(Stones stones) {
    this.stones = stones;
    setFocusable(false);
    setContentAreaFilled(false);
    setBorderPainted(false);
    setFocusPainted(false);
    setOpaque(false);
    setRolloverEnabled(true);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  }

  void setTexts(String title, String detail) {
    if (!title.equals(this.title) || !detail.equals(this.detail)) {
      this.title = title;
      this.detail = detail;
      getAccessibleContext().setAccessibleName(title + ", " + detail);
      repaint();
    }
  }

  String title() {
    return title;
  }

  String detail() {
    return detail;
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      GrillMeStyle.smooth(g);
      boolean enabled = isEnabled();
      boolean hover = enabled && getModel().isRollover();
      boolean pressed = enabled && getModel().isArmed() && getModel().isPressed();
      int w = getWidth();
      int h = getHeight();
      g.setColor(
          pressed
              ? GrillMeStyle.SURFACE
              : hover ? new java.awt.Color(0x2d, 0x33, 0x35) : GrillMeStyle.RAISED);
      g.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
      g.setColor(hover ? GrillMeStyle.alpha(GrillMeStyle.FLAME, 170) : GrillMeStyle.LINE);
      g.setStroke(new BasicStroke(hover ? 1.5f : 1f));
      g.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);
      if (!enabled) {
        g.setComposite(
            java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.45f));
      }
      int cy = h / 2;
      int r = 12;
      int iconX = 18 + r;
      if (stones == Stones.BOTH) {
        GrillMeStyle.paintStone(g, iconX - 5, cy, r, true);
        GrillMeStyle.paintStone(g, iconX + 7, cy, r, false);
      } else {
        GrillMeStyle.paintStone(g, iconX, cy, r, stones == Stones.BLACK);
      }
      int textX = 18 + r * 2 + 22;
      int chevronSpace = 30;
      Font titleFont = GrillMeStyle.font(title, Font.BOLD, 16);
      g.setFont(titleFont);
      FontMetrics tm = g.getFontMetrics();
      g.setColor(GrillMeStyle.TEXT);
      g.drawString(fit(title, tm, w - textX - chevronSpace), textX, cy - 3);
      Font detailFont = GrillMeStyle.font(detail, Font.PLAIN, 14);
      g.setFont(detailFont);
      FontMetrics dm = g.getFontMetrics();
      g.setColor(enabled ? GrillMeStyle.FLAME_HOT : GrillMeStyle.MUTED);
      g.drawString(fit(detail, dm, w - textX - chevronSpace), textX, cy + dm.getAscent() + 1);
      g.setColor(hover ? GrillMeStyle.FLAME : GrillMeStyle.MUTED);
      g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      int cx = w - 22;
      g.drawLine(cx - 4, cy - 6, cx + 2, cy);
      g.drawLine(cx + 2, cy, cx - 4, cy + 6);
    } finally {
      g.dispose();
    }
  }

  static String fit(String text, FontMetrics metrics, int width) {
    if (metrics.stringWidth(text) <= width) {
      return text;
    }
    String ellipsis = "…";
    int end = text.length();
    while (end > 0 && metrics.stringWidth(text.substring(0, end) + ellipsis) > width) {
      end--;
    }
    return text.substring(0, end) + ellipsis;
  }
}
