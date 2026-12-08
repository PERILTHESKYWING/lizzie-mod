package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JButton;

/**
 * The flat "Grill Me" button under the blunder list, so the training is one click away from the
 * blunders it uses even when the top toolbar does not show its button. Follows the sidebar's light
 * or dark palette.
 */
final class GrillMeLink extends JButton {
  static final int HEIGHT = 34;

  GrillMeLink(Runnable open) {
    setFocusable(false);
    setContentAreaFilled(false);
    setBorderPainted(false);
    setFocusPainted(false);
    setOpaque(false);
    setRolloverEnabled(true);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    addActionListener(event -> open.run());
    refreshText();
  }

  /** Takes the label and tooltip of the current language. */
  void refreshText() {
    setText(GrillMePanel.text("GrillMe.button", "Grill Me"));
    setToolTipText(
        GrillMePanel.text(
            "GrillMe.button.tip", "Find better moves than the blunders of this game"));
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(super.getPreferredSize().width, HEIGHT);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      GrillMeStyle.smooth(g);
      int width = getWidth();
      int height = getHeight();
      if (getModel().isRollover()) {
        g.setColor(SidebarPanel.rowHighlightColor(false));
        g.fillRoundRect(0, 0, width - 1, height - 1, 10, 10);
      }
      g.setColor(SidebarPanel.rowSeparatorColor());
      g.setStroke(new BasicStroke(1f));
      g.drawRoundRect(0, 0, width - 1, height - 1, 10, 10);
      String label = getText() == null ? "" : getText();
      Font font = GrillMeStyle.font(label, Font.BOLD, 13);
      g.setFont(font);
      FontMetrics metrics = g.getFontMetrics();
      int flame = 16;
      int x = (width - metrics.stringWidth(label) - flame - 6) / 2;
      GrillMeStyle.paintFlame(g, x + flame / 2f, height / 2f + flame / 2f, flame);
      g.setColor(SidebarPanel.primaryTextColor());
      g.drawString(label, x + flame + 6, (height - metrics.getHeight()) / 2 + metrics.getAscent());
    } finally {
      g.dispose();
    }
  }
}
