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
 * A chunky, flat button of Grill Me: a solid face on a darker lip that sinks when pressed, with a
 * big rounded label. It never takes keyboard focus, so Space and the board's shortcuts stay with
 * the board.
 */
final class GrillButton extends JButton {
  enum Kind {
    /** The one main action, such as Next: porcelain blue. */
    PRIMARY,
    /** White, for actions beside the main one, such as Try again. */
    SECONDARY,
    /** Text only, for minor actions such as Skip. */
    GHOST,
    /** Jade, for going back to the puzzle. */
    ACCENT
  }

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

  /** The label's size for each kind. */
  static int textSize(Kind kind) {
    switch (kind) {
      case PRIMARY:
        return 22;
      case GHOST:
        return 18;
      default:
        return 20;
    }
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
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
      }
      int width = getWidth();
      int height = getHeight();
      int lip = GrillMeStyle.LIP;
      Color text;
      int sink = 0;
      if (kind == Kind.GHOST) {
        // A frosted pill, so the label reads over any part of the painting behind it.
        g.setColor(GrillMeStyle.alpha(Color.WHITE, pressed ? 235 : hover ? 215 : 170));
        g.fillRoundRect(0, 0, width, height, height, height);
        text = GrillMeStyle.BODY;
      } else {
        Color face;
        switch (kind) {
          case PRIMARY:
            face = hover && !pressed ? GrillMeStyle.BLUE_HOVER : GrillMeStyle.BLUE;
            text = GrillMeStyle.ON_COLOR;
            break;
          case ACCENT:
            face = GrillMeStyle.GREAT;
            text = GrillMeStyle.ON_COLOR;
            break;
          case SECONDARY:
          default:
            face =
                pressed
                    ? GrillMeStyle.CARD_PRESSED
                    : hover ? GrillMeStyle.CARD_HOVER : GrillMeStyle.CARD;
            text = GrillMeStyle.TEXT;
            break;
        }
        sink = pressed ? lip - 1 : 0;
        Color base = kind == Kind.PRIMARY ? GrillMeStyle.BLUE : face;
        g.setColor(kind == Kind.SECONDARY ? GrillMeStyle.CARD_EDGE : GrillMeStyle.edge(base));
        g.fillRoundRect(0, sink, width, height - sink, GrillMeStyle.ARC, GrillMeStyle.ARC);
        g.setColor(face);
        g.fillRoundRect(0, sink, width, height - lip, GrillMeStyle.ARC, GrillMeStyle.ARC);
      }
      String label = getText() == null ? "" : getText();
      int size = textSize(kind);
      Font font = GrillMeStyle.font(label, Font.BOLD, size);
      while (size > 15 && g.getFontMetrics(font).stringWidth(label) > width - 16) {
        font = GrillMeStyle.font(label, Font.BOLD, --size);
      }
      g.setFont(font);
      FontMetrics metrics = g.getFontMetrics();
      int faceHeight = kind == Kind.GHOST ? height : height - lip;
      g.setColor(text);
      g.drawString(
          GrillChoiceCard.fit(label, metrics, width - 12),
          (width - Math.min(width - 12, metrics.stringWidth(label))) / 2,
          sink + (faceHeight - metrics.getHeight()) / 2 + metrics.getAscent());
    } finally {
      g.dispose();
    }
  }
}
