package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.List;

/**
 * What a drill asks, on a board of its own at the top of the column: whose turn it is as a stone,
 * and the question in large words. Once it is answered, the board says how it went.
 */
final class PracticeAsk extends StudyPart implements StudyColumn.ByWidth {
  private static final int SIDE = 16;
  private static final int LINE = 29;
  private static final int STONE = 15;

  private String text = "";
  private Boolean black;
  private Color face = StudyUi.RAISED;
  private Color ink = StudyUi.TEXT;

  /**
   * @param black the colour of the stone beside the words, or null for none
   */
  void ask(String question, Boolean black) {
    set(question, black, StudyUi.RAISED, StudyUi.TEXT);
  }

  void right(String words) {
    set(words, null, StudyUi.GREEN, new Color(0x10, 0x22, 0x16));
  }

  void wrong(String words) {
    set(words, null, StudyUi.RED, new Color(0x2B, 0x12, 0x0C));
  }

  private void set(String words, Boolean stone, Color face, Color ink) {
    text = words;
    black = stone;
    this.face = face;
    this.ink = ink;
    describe(words);
    revalidate();
    repaint();
  }

  String text() {
    return text;
  }

  private int left() {
    return SIDE + (black == null ? 0 : 2 * STONE + 14);
  }

  private List<String> lines(FontMetrics metrics, int width) {
    return StudyUi.wrap(metrics, text, width - left() - SIDE);
  }

  @Override
  public int heightFor(int width) {
    FontMetrics metrics = getFontMetrics(StudyUi.font(text, true, StudyUi.LARGE));
    return Math.max(2, lines(metrics, width).size()) * LINE + 2 * 14;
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
      g.setColor(face);
      g.fillRoundRect(0, 0, getWidth(), getHeight(), StudyUi.ARC, StudyUi.ARC);
      if (black != null) {
        StudyStoneButton.paintStone(g, black, SIDE + STONE, getHeight() / 2.0, STONE);
      }
      g.setFont(StudyUi.font(text, true, StudyUi.LARGE));
      FontMetrics metrics = g.getFontMetrics();
      List<String> lines = lines(metrics, getWidth());
      g.setColor(ink);
      float middle = getHeight() / 2f - (lines.size() - 1) * LINE / 2f;
      for (String line : lines) {
        g.drawString(line, left(), StudyUi.baseline(metrics, middle));
        middle += LINE;
      }
    } finally {
      g.dispose();
    }
  }
}
