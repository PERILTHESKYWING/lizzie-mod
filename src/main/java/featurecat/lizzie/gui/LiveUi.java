package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;

/** Shared pieces of the live-game windows (Yike, Fox): dark surfaces and the accent colour. */
final class LiveUi {
  private LiveUi() {}

  static void primary(javax.swing.JButton b) {
    b.setFocusable(false);
    b.setBackground(accentFill());
    b.setForeground(Color.WHITE);
    b.setOpaque(true);
    b.setBorderPainted(false);
    b.setFont(b.getFont().deriveFont(Font.BOLD));
    b.setBorder(BorderFactory.createEmptyBorder(6, 16, 6, 16));
    b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  }

  /** The fill of a pressed-first button or a chosen tab. */
  static Color accentFill() {
    return AppleStyleSupport.workspacePrimary(new Color(0x0F, 0x76, 0x6E));
  }

  /** The edge around such a button. */
  static Color accentEdge() {
    return XianjingStyle.pick(new Color(12, 98, 92), XianjingStyle.JADE_PRESSED);
  }

  /** A search field that shows a hint while it is empty. */
  static final class HintField extends javax.swing.JTextField {
    private final String hint;

    HintField(String hint) {
      this.hint = hint;
      setBackground(ExplorerTheme.TRACK);
      setForeground(ExplorerTheme.TEXT);
      setCaretColor(ExplorerTheme.TEXT);
      setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
    }

    @Override
    protected void paintComponent(Graphics g0) {
      super.paintComponent(g0);
      if (!getText().isEmpty()) return;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setColor(ExplorerTheme.MUTED);
      g.setFont(getFont());
      java.awt.Insets in = getInsets();
      g.drawString(hint, in.left, in.top + g.getFontMetrics().getAscent());
      g.dispose();
    }
  }
}
