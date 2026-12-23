package featurecat.lizzie.gui;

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
      if (!enabled) {
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.5f));
      }
      int w = getWidth();
      int h = getHeight();
      int lip = GrillMeStyle.LIP;
      int sink = pressed ? lip - 1 : 0;
      g.setColor(GrillMeStyle.CARD_EDGE);
      g.fillRoundRect(0, sink, w, h - sink, GrillMeStyle.ARC, GrillMeStyle.ARC);
      g.setColor(
          pressed
              ? GrillMeStyle.CARD_PRESSED
              : hover ? GrillMeStyle.CARD_HOVER : GrillMeStyle.CARD);
      g.fillRoundRect(0, sink, w, h - lip, GrillMeStyle.ARC, GrillMeStyle.ARC);
      int cy = sink + (h - lip) / 2;
      int r = 15;
      int iconX = 18 + r;
      if (stones == Stones.BOTH) {
        GrillMeStyle.paintStone(g, iconX - 6, cy, r, true);
        GrillMeStyle.paintStone(g, iconX + 8, cy, r, false);
      } else {
        GrillMeStyle.paintStone(g, iconX, cy, r, stones == Stones.BLACK);
      }
      int textX = 18 + r * 2 + 24;
      int chevronSpace = 36;
      Font titleFont = GrillMeStyle.font(title, Font.BOLD, 21);
      g.setFont(titleFont);
      FontMetrics tm = g.getFontMetrics();
      g.setColor(GrillMeStyle.TEXT);
      g.drawString(fit(title, tm, w - textX - chevronSpace), textX, cy - 4);
      Font detailFont = GrillMeStyle.font(detail, Font.BOLD, 18);
      g.setFont(detailFont);
      FontMetrics dm = g.getFontMetrics();
      g.setColor(enabled ? GrillMeStyle.BLUE : GrillMeStyle.MUTED);
      g.drawString(fit(detail, dm, w - textX - chevronSpace), textX, cy + dm.getAscent() - 1);
      GrillMeStyle.paintChevron(g, w - 24, cy, 13, hover ? GrillMeStyle.BLUE : GrillMeStyle.MUTED);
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
