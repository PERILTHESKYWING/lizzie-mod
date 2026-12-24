package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import javax.swing.JButton;

/** A stone to click on: whose moves a study tool looks at. */
final class StudyStoneButton extends JButton {
  static final Color BLACK_STONE = new Color(0x14, 0x15, 0x17);
  static final Color WHITE_STONE = new Color(0xF4, 0xF2, 0xEC);

  private final boolean black;
  private boolean chosen;
  private String word = "";

  StudyStoneButton(boolean black, String name, Runnable action) {
    this.black = black;
    setFocusable(false);
    setContentAreaFilled(false);
    setBorderPainted(false);
    setOpaque(false);
    setRolloverEnabled(true);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    setToolTipText(name);
    getAccessibleContext().setAccessibleName(name);
    addActionListener(event -> action.run());
  }

  /** Writes the colour beside the stone. */
  StudyStoneButton withWord() {
    word = getAccessibleContext().getAccessibleName();
    setToolTipText(null);
    return this;
  }

  void setChosen(boolean value) {
    chosen = value;
    repaint();
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(44, 44);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      if (chosen || getModel().isRollover()) {
        g.setColor(StudyUi.RAISED);
        g.fillRoundRect(0, 0, getWidth(), getHeight(), StudyUi.ARC, StudyUi.ARC);
      }
      double radius = chosen ? 13 : 10;
      if (word.isEmpty()) {
        paintStone(g, black, getWidth() / 2.0, getHeight() / 2.0, radius);
        return;
      }
      g.setFont(StudyUi.font(word, true, StudyUi.BODY));
      FontMetrics metrics = g.getFontMetrics();
      double left = (getWidth() - 36 - metrics.stringWidth(word)) / 2.0;
      paintStone(g, black, left + 13, getHeight() / 2.0, radius);
      g.setColor(chosen ? StudyUi.TEXT : StudyUi.MUTED);
      g.drawString(word, (float) left + 36, StudyUi.baseline(metrics, getHeight() / 2f));
    } finally {
      g.dispose();
    }
  }

  /** A flat stone that reads on the dark surface in either colour. */
  static void paintStone(Graphics2D g, boolean black, double x, double y, double radius) {
    Ellipse2D stone = new Ellipse2D.Double(x - radius, y - radius, 2 * radius, 2 * radius);
    g.setColor(black ? BLACK_STONE : WHITE_STONE);
    g.fill(stone);
    if (black) {
      g.setColor(StudyUi.MUTED);
      g.setStroke(new BasicStroke(1.4f));
      g.draw(stone);
    }
  }
}
