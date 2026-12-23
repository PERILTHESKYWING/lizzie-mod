package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/**
 * One line at the foot of the board, like the subtitle of a film: it comes up, stays long enough to
 * be read and leaves. It never takes the mouse.
 */
final class StudyCaption extends StudyPart {
  private static final int IN = 240;
  private static final int OUT = 200;
  private static final int RISE = 16;

  private final StudyMotion motion = new StudyMotion();
  private String text = "";
  private double shown;

  StudyCaption() {
    setVisible(false);
  }

  /** Says {@code text} at the foot of {@code board}, a rectangle of the parent. */
  void say(String text, Rectangle board) {
    this.text = text;
    describe(text);
    Dimension size = getPreferredSize();
    int width = Math.min(size.width, Math.max(0, board.width - 20));
    setBounds(
        board.x + (board.width - width) / 2,
        board.y + board.height - size.height - 18,
        width,
        size.height);
    setVisible(true);
    int read = 1400 + 55 * text.length();
    int all = IN + read + OUT;
    motion.play(
        all,
        t -> {
          double at = t * all;
          double next =
              at < IN
                  ? StudyMotion.settle(at / IN)
                  : at > IN + read ? 1 - (at - IN - read) / OUT : 1;
          if (next != shown) {
            shown = Math.max(0, Math.min(1, next));
            repaint();
          }
        },
        () -> setVisible(false));
  }

  String text() {
    return text;
  }

  void leave() {
    motion.stop();
    setVisible(false);
  }

  @Override
  public boolean contains(int x, int y) {
    return false;
  }

  @Override
  public Dimension getPreferredSize() {
    FontMetrics metrics = getFontMetrics(StudyUi.font(text, true, StudyUi.LARGE));
    return new Dimension(metrics.stringWidth(text) + 44, 50 + RISE);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (shown <= 0) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      g.translate(0, RISE * (1 - shown));
      g.setColor(StudyUi.alpha(StudyUi.SURFACE, 0.94 * shown));
      g.fillRoundRect(0, 0, getWidth(), 50, StudyUi.ARC * 2, StudyUi.ARC * 2);
      g.setFont(StudyUi.font(text, true, StudyUi.LARGE));
      FontMetrics metrics = g.getFontMetrics();
      String line = StudyUi.fit(metrics, text, getWidth() - 20);
      g.setColor(StudyUi.alpha(StudyUi.TEXT, shown));
      g.drawString(
          line, (getWidth() - metrics.stringWidth(line)) / 2f, StudyUi.baseline(metrics, 25));
    } finally {
      g.dispose();
    }
  }
}
