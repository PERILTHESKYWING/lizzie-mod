package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Font;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JTable;

/**
 * The colours of the Opening Explorer and its windows: the same dark surfaces as the sidebar and
 * the candidate table beside it, so the explorer looks like part of the main window. They are read
 * once: after the 仙境 look is switched, the explorer follows at the next start.
 */
final class ExplorerTheme {
  static final Color SURFACE = XianjingStyle.room(CandidateTableStyle.SURFACE);
  static final Color SURFACE_ALT = XianjingStyle.room(CandidateTableStyle.SURFACE_ALT);
  static final Color HEADER = XianjingStyle.room(CandidateTableStyle.HEADER);
  static final Color TEXT = XianjingStyle.room(CandidateTableStyle.TEXT);
  static final Color MUTED = XianjingStyle.room(CandidateTableStyle.HEADER_TEXT);
  static final Color BORDER = XianjingStyle.room(CandidateTableStyle.BORDER);
  static final Color TRACK = XianjingStyle.room(new Color(0x3A, 0x3E, 0x44));
  static final Color HOVER = new Color(255, 255, 255, 22);
  static final Color SELECTED_ROW = new Color(255, 255, 255, 34);

  private ExplorerTheme() {}

  /** A flat button in the dark header: no box until hovered, light text. */
  static <B extends AbstractButton> B flat(B button) {
    button.setFocusable(false);
    button.setContentAreaFilled(false);
    button.setBorderPainted(false);
    button.setOpaque(false);
    button.setForeground(TEXT);
    button.setBorder(BorderFactory.createEmptyBorder(3, 7, 3, 7));
    button.addMouseListener(
        new java.awt.event.MouseAdapter() {
          @Override
          public void mouseEntered(java.awt.event.MouseEvent e) {
            button.setContentAreaFilled(true);
            button.setBackground(TRACK);
          }

          @Override
          public void mouseExited(java.awt.event.MouseEvent e) {
            button.setContentAreaFilled(false);
          }
        });
    return button;
  }

  static void label(JComponent c, boolean muted, float size, int style) {
    c.setForeground(muted ? MUTED : TEXT);
    c.setFont(c.getFont().deriveFont(style, size));
  }

  /** Dark table: surfaces, header and selection in the explorer colours. */
  static void table(JTable t) {
    t.setBackground(SURFACE);
    t.setForeground(TEXT);
    t.setGridColor(BORDER);
    t.setShowVerticalLines(false);
    t.setSelectionBackground(XianjingStyle.room(new Color(0x2F, 0x6B, 0x5E)));
    t.setSelectionForeground(TEXT);
    t.setRowHeight(Math.max(22, t.getRowHeight() + 4));
    t.getTableHeader().setBackground(HEADER);
    t.getTableHeader().setForeground(MUTED);
    t.getTableHeader().setFont(t.getTableHeader().getFont().deriveFont(Font.BOLD));
  }
}
