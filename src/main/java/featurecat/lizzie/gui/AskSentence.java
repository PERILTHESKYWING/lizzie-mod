package featurecat.lizzie.gui;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;

/** A sentence of an answer with a play mark: a click shows on the board what it says. */
final class AskSentence extends StudyPart implements StudyColumn.ByWidth {
  private static final int LEFT = 34;
  private static final int LINE = 24;
  private static final int EDGE = 9;

  private final String text;
  private boolean chosen;
  private boolean hover;

  AskSentence(String text, Runnable clicked) {
    this.text = text;
    describe(text);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            if (event.getButton() == MouseEvent.BUTTON1) clicked.run();
          }

          @Override
          public void mouseEntered(MouseEvent event) {
            hover = true;
            repaint();
          }

          @Override
          public void mouseExited(MouseEvent event) {
            hover = false;
            repaint();
          }
        });
  }

  void setChosen(boolean value) {
    chosen = value;
    repaint();
  }

  String text() {
    return text;
  }

  private FontMetrics metrics() {
    return getFontMetrics(StudyUi.font(text, false, StudyUi.BODY));
  }

  @Override
  public int heightFor(int width) {
    return StudyUi.wrap(metrics(), text, width - LEFT - 12).size() * LINE + 2 * EDGE;
  }

  @Override
  public Dimension getPreferredSize() {
    int width = getWidth() > 0 ? getWidth() : 300;
    return new Dimension(width, heightFor(width));
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      if (chosen || hover) {
        g.setColor(StudyUi.RAISED);
        g.fillRoundRect(0, 0, getWidth(), getHeight(), StudyUi.ARC, StudyUi.ARC);
      }
      double middle = EDGE + LINE / 2.0;
      Path2D play = new Path2D.Double();
      play.moveTo(13, middle - 6);
      play.lineTo(23, middle);
      play.lineTo(13, middle + 6);
      play.closePath();
      g.setColor(chosen ? StudyUi.WOOD : StudyUi.MUTED);
      g.fill(play);
      g.setFont(StudyUi.font(text, false, StudyUi.BODY));
      FontMetrics metrics = g.getFontMetrics();
      g.setColor(StudyUi.TEXT);
      float y = EDGE + LINE / 2f;
      for (String line : StudyUi.wrap(metrics, text, getWidth() - LEFT - 12)) {
        g.drawString(line, LEFT, StudyUi.baseline(metrics, y));
        y += LINE;
      }
    } finally {
      g.dispose();
    }
  }
}
