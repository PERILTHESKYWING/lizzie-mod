package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.BorderFactory;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** A line to write in. */
final class StudyField extends JTextField {
  StudyField(String text, Runnable entered) {
    super(text);
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(4, 14, 4, 14));
    setForeground(StudyUi.TEXT);
    setCaretColor(StudyUi.TEXT);
    setSelectionColor(StudyUi.WOOD);
    setSelectedTextColor(StudyUi.ON_WOOD);
    addActionListener(event -> entered.run());
    getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent event) {
                fit();
              }

              @Override
              public void removeUpdate(DocumentEvent event) {
                fit();
              }

              @Override
              public void changedUpdate(DocumentEvent event) {}
            });
    fit();
  }

  /** The typeface that can show what is written. */
  private void fit() {
    setFont(StudyUi.font(getText(), false, StudyUi.LARGE));
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(super.getPreferredSize().width, 48);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      g.setColor(StudyUi.RAISED);
      g.fillRoundRect(0, 0, getWidth(), getHeight(), StudyUi.ARC, StudyUi.ARC);
      g.setColor(isFocusOwner() ? StudyUi.MUTED : StudyUi.LINE);
      g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, StudyUi.ARC, StudyUi.ARC);
    } finally {
      g.dispose();
    }
    super.paintComponent(graphics);
  }
}
