package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JButton;

/**
 * A flat button of the Grill Me panel in its warm palette, with large labels. It never takes
 * keyboard focus, so Space and the board's shortcuts stay with the board.
 */
final class GrillButton extends JButton {
  enum Kind {
    /** The one main action, such as Next. */
    PRIMARY,
    /** Filled, for actions beside the main one, such as Try again. */
    SECONDARY,
    /** An outline only, for minor actions such as Skip. */
    GHOST,
    /** A teal outline, for going back to the puzzle. */
    ACCENT
  }

  private static final Color PRIMARY_INK = new Color(0x2b, 0x15, 0x06);
  private final Kind kind;

  private GrillButton(Kind kind) {
    this.kind = kind;
    setFocusable(false);
    setContentAreaFilled(false);
    setBorderPainted(false);
    setFocusPainted(false);
    setOpaque(false);
    setRolloverEnabled(true);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  }

  static GrillButton primary() {
    return new GrillButton(Kind.PRIMARY);
  }

  static GrillButton secondary() {
    return new GrillButton(Kind.SECONDARY);
  }

  static GrillButton ghost() {
    return new GrillButton(Kind.GHOST);
  }

  static GrillButton accent() {
    return new GrillButton(Kind.ACCENT);
  }

  Kind kind() {
    return kind;
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      GrillMeStyle.smooth(g);
      boolean enabled = isEnabled();
      boolean hover = enabled && getModel().isRollover();
      boolean pressed = enabled && getModel().isArmed() && getModel().isPressed();
      Color fill;
      Color border;
      Color text;
      switch (kind) {
        case PRIMARY:
          fill =
              pressed
                  ? GrillMeStyle.FLAME.darker()
                  : hover ? GrillMeStyle.FLAME_HOT : GrillMeStyle.FLAME;
          border = null;
          text = PRIMARY_INK;
          break;
        case ACCENT:
          fill = GrillMeStyle.alpha(GrillBoardMarks.AI_MOVE, hover ? 64 : 40);
          border = GrillBoardMarks.AI_MOVE;
          text = GrillMeStyle.TEXT;
          break;
        case GHOST:
          fill = hover ? GrillMeStyle.SURFACE : null;
          border = GrillMeStyle.LINE;
          text = GrillMeStyle.BODY;
          break;
        case SECONDARY:
        default:
          fill = pressed ? GrillMeStyle.SURFACE : hover ? GrillMeStyle.LINE : GrillMeStyle.RAISED;
          border = GrillMeStyle.LINE;
          text = GrillMeStyle.TEXT;
          break;
      }
      if (!enabled) {
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.42f));
      }
      int width = getWidth();
      int height = getHeight();
      if (fill != null) {
        g.setColor(fill);
        g.fillRoundRect(0, 0, width - 1, height - 1, 12, 12);
      }
      if (border != null) {
        g.setColor(border);
        g.drawRoundRect(0, 0, width - 1, height - 1, 12, 12);
      }
      String label = getText() == null ? "" : getText();
      g.setFont(
          GrillMeStyle.font(
              label, kind == Kind.PRIMARY ? Font.BOLD : Font.PLAIN, kind == Kind.GHOST ? 15 : 17));
      FontMetrics metrics = g.getFontMetrics();
      g.setColor(text);
      g.drawString(
          label,
          (width - metrics.stringWidth(label)) / 2,
          (height - metrics.getHeight()) / 2 + metrics.getAscent());
    } finally {
      g.dispose();
    }
  }
}
