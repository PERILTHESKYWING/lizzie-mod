package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;

/** The time that is left, the puzzles solved, and a stone for every miss that is still allowed. */
final class RushClock extends StudyPart {
  private long millis;
  private int solved;
  private int lives;
  private int best;
  private long second = -1;

  /** The run is over: only what it brought. */
  void over(int solved, int best) {
    show(0, solved, -1, best);
  }

  void show(long millis, int solved, int lives, int best) {
    long now = (millis + 999) / 1000;
    boolean same =
        now == second && solved == this.solved && lives == this.lives && best == this.best;
    this.millis = millis;
    this.solved = solved;
    this.lives = lives;
    this.best = best;
    second = now;
    if (same) return;
    describe(time() + ", " + solved + " " + StudyTexts.get("Study.rush.solved"));
    repaint();
  }

  String time() {
    return second / 60 + ":" + (second % 60 < 10 ? "0" : "") + second % 60;
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(300, lives < 0 ? 80 : 150);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      boolean over = lives < 0;
      int solvedAt = over ? 0 : getWidth() * 11 / 25;
      int bestAt = over ? getWidth() * 11 / 25 : getWidth() * 37 / 50;
      if (!over) {
        big(g, time(), 0, millis <= 20_000 ? StudyUi.RED : StudyUi.TEXT);
        word(g, StudyTexts.get("Study.rush.left"), 0, solvedAt);
      }
      big(g, String.valueOf(solved), solvedAt, StudyUi.TEXT);
      word(g, StudyTexts.get("Study.rush.solved"), solvedAt, bestAt);
      if (best > 0) {
        big(g, String.valueOf(best), bestAt, StudyUi.MUTED);
        word(g, StudyTexts.get("Study.rush.top"), bestAt, getWidth());
      }
      for (int i = 0; !over && i < RushDrill.LIVES; i++) {
        int x = 15 + i * 36;
        if (i < lives) StudyStoneButton.paintStone(g, false, x, 122, 13);
        else {
          g.setColor(StudyUi.LINE);
          g.draw(new java.awt.geom.Ellipse2D.Double(x - 13, 109, 26, 26));
        }
      }
    } finally {
      g.dispose();
    }
  }

  private static void big(Graphics2D g, String text, int x, java.awt.Color color) {
    g.setFont(StudyUi.font(text, true, StudyUi.HUGE));
    g.setColor(color);
    g.drawString(text, x, 46);
  }

  private static void word(Graphics2D g, String text, int x, int end) {
    g.setFont(StudyUi.font(text, false, StudyUi.BODY));
    FontMetrics metrics = g.getFontMetrics();
    g.setColor(StudyUi.MUTED);
    g.drawString(StudyUi.fit(metrics, text, end - x - 8), x + 1, 72);
  }
}
