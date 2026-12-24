package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;

/** A large number with a word under it, and beside it what the last answer did to it. */
final class PuzzleScore extends StudyPart {
  private static final int COUNT_MILLIS = 700;

  private final StudyMotion motion = new StudyMotion();
  private final String word;
  private int number;
  private double shown;
  private int change;
  private String note = "";

  PuzzleScore(String word) {
    this.word = word;
  }

  /** Shows the number at once. */
  void set(int value) {
    motion.stop();
    number = value;
    shown = value;
    change = 0;
    describe(value + " " + word);
    repaint();
  }

  /** Counts up or down to the number, which the last answer changed. */
  void count(int value) {
    double from = number;
    number = value;
    change = value - (int) Math.round(from);
    describe(value + " " + word);
    motion.play(
        COUNT_MILLIS,
        t -> {
          shown = from + (value - from) * StudyMotion.settle(t);
          repaint();
        });
  }

  /** A second line under the word, or "". */
  void note(String text) {
    note = text;
    repaint();
  }

  int number() {
    return number;
  }

  int change() {
    return change;
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(300, 110);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      String value = String.valueOf(Math.round(shown));
      g.setFont(StudyUi.font(value, true, StudyUi.HUGE));
      FontMetrics metrics = g.getFontMetrics();
      g.setColor(StudyUi.TEXT);
      g.drawString(value, 0, 46);
      int right = metrics.stringWidth(value) + 14;
      if (change != 0) {
        String by = (change > 0 ? "+" : "\u2212") + Math.abs(change);
        g.setFont(StudyUi.font(by, true, StudyUi.LARGE));
        g.setColor(change > 0 ? StudyUi.GREEN : StudyUi.RED);
        g.drawString(by, right, 45);
      }
      line(g, word, StudyUi.MUTED, 72);
      line(g, note, StudyUi.MUTED, 96);
    } finally {
      g.dispose();
    }
  }

  private void line(Graphics2D g, String text, Color color, int y) {
    if (text.isEmpty()) return;
    g.setFont(StudyUi.font(text, false, StudyUi.BODY));
    g.setColor(color);
    g.drawString(StudyUi.fit(g.getFontMetrics(), text, getWidth()), 1, y);
  }
}
