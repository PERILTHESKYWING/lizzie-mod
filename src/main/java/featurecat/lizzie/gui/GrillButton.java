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
 * A flat button of Grill Me with a big label: jade for the main action, a dark card with a hairline
 * for the others. It never takes keyboard focus, so Space and the board's shortcuts stay with the
 * board.
 */
final class GrillButton extends JButton {
  enum Kind {
    /** The one main action, such as Next: jade. */
    PRIMARY,
    /** A dark card, for actions beside the main one, such as Try again. */
    SECONDARY,
    /** Text only, for minor actions such as Skip. */
    GHOST,
    /** A dark card with celadon text, for going back to the puzzle. */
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
      Color text = GrillMeStyle.TEXT;
      if (kind == Kind.GHOST) {
        // Text on the painting; the key only shows under the pointer.
        if (hover || pressed) {
          g.setColor(GrillMeStyle.CARD);
          g.fillRoundRect(0, 0, width, height, GrillMeStyle.ARC, GrillMeStyle.ARC);
        }
      } else if (kind == Kind.PRIMARY) {
        g.setColor(
            pressed
                ? GrillMeStyle.JADE_PRESSED
                : hover ? GrillMeStyle.JADE_HOVER : GrillMeStyle.JADE);
        g.fillRoundRect(0, 0, width, height, GrillMeStyle.ARC, GrillMeStyle.ARC);
      } else {
        GrillMeStyle.paintCard(
            g,
            0,
            0,
            width,
            height,
            pressed
                ? GrillMeStyle.CARD_PRESSED
                : hover ? GrillMeStyle.CARD_HOVER : GrillMeStyle.CARD);
        text = kind == Kind.ACCENT ? GrillMeStyle.ACCENT : GrillMeStyle.TEXT;
      }
      String label = getText() == null ? "" : getText();
      int size = textSize(kind);
      Font font = GrillMeStyle.font(label, Font.BOLD, size);
      while (size > 15 && g.getFontMetrics(font).stringWidth(label) > width - 16) {
        font = GrillMeStyle.font(label, Font.BOLD, --size);
      }
      g.setFont(font);
      FontMetrics metrics = g.getFontMetrics();
      g.setColor(text);
      g.drawString(
          GrillChoiceCard.fit(label, metrics, width - 12),
          (width - Math.min(width - 12, metrics.stringWidth(label))) / 2,
          (height - metrics.getHeight()) / 2 + metrics.getAscent());
    } finally {
      g.dispose();
    }
  }
}
