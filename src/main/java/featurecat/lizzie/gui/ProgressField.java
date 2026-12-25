package featurecat.lizzie.gui;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** One line to write in, on white paper, with a hint while it is empty. */
final class ProgressField extends JTextField {
  private final String hint;
  private final int size;

  /**
   * @param changed called whenever what is written changes
   */
  ProgressField(String hint, int size, Runnable changed) {
    this.hint = hint;
    this.size = size;
    setOpaque(false);
    setForeground(ProgressStyle.TEXT);
    setCaretColor(ProgressStyle.JADE);
    setFont(StudyUi.font("", false, size));
    putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    setBorder(BorderFactory.createEmptyBorder(6, 18, 6, 18));
    getAccessibleContext().setAccessibleName(hint);
    getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                written();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                written();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {}

              private void written() {
                setFont(StudyUi.font(getText(), false, size));
                changed.run();
              }
            });
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    StudyUi.smooth(g);
    int arc = 2 * ProgressStyle.ARC;
    g.setColor(ProgressStyle.CARD);
    g.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
    if (getText().isEmpty()) {
      ProgressStyle.fitted(
          g,
          hint,
          false,
          size,
          ProgressStyle.MUTED,
          getInsets().left,
          getHeight() / 2.0 + size * 0.35,
          getWidth() - 2.0 * getInsets().left);
    }
    g.dispose();
    super.paintComponent(graphics);
  }
}
