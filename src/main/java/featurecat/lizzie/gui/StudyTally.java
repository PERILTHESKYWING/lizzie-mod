package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * A few big numbers beside each other, each with the word it counts under it. One of them can be
 * picked, to see only what it counts.
 */
final class StudyTally extends StudyPart {
  /**
   * @param meaning the word explained in a sentence, for those who point at it; may be null
   */
  record Count(int number, String word, Color color, String meaning) {}

  private final IntConsumer picked;
  private List<Count> counts = List.of();
  private int chosen = -1;
  private int hover = -1;

  /**
   * @param picked hears the place of the count that was clicked
   */
  StudyTally(IntConsumer picked) {
    this.picked = picked;
    MouseAdapter mouse =
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            int count = at(event.getX());
            if (event.getButton() == MouseEvent.BUTTON1 && isPickable(count)) picked.accept(count);
          }

          @Override
          public void mouseMoved(MouseEvent event) {
            point(at(event.getX()));
          }

          @Override
          public void mouseExited(MouseEvent event) {
            point(-1);
          }
        };
    addMouseListener(mouse);
    addMouseMotionListener(mouse);
  }

  private int at(int x) {
    return counts.isEmpty() ? -1 : Math.min(counts.size() - 1, x * counts.size() / getWidth());
  }

  private boolean isPickable(int count) {
    return count >= 0 && counts.size() > 1 && counts.get(count).number() > 0;
  }

  private void point(int count) {
    if (count == hover) return;
    hover = count;
    setToolTipText(count < 0 ? null : counts.get(count).meaning());
    setCursor(
        isPickable(count)
            ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            : Cursor.getDefaultCursor());
    repaint();
  }

  void show(List<Count> counts) {
    if (counts.equals(this.counts)) return;
    this.counts = List.copyOf(counts);
    if (hover >= counts.size()) hover = -1;
    StringBuilder name = new StringBuilder();
    for (Count count : counts) {
      name.append(count.number()).append(' ').append(count.word()).append(' ');
    }
    describe(name.toString().trim());
    repaint();
  }

  /** Marks the picked count, or none with -1. */
  void choose(int count) {
    if (count == chosen) return;
    chosen = count;
    repaint();
  }

  int chosen() {
    return chosen;
  }

  List<Count> counts() {
    return counts;
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(300, 84);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (counts.isEmpty()) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      int each = getWidth() / counts.size();
      for (int i = 0; i < counts.size(); i++) {
        Count count = counts.get(i);
        boolean away = chosen >= 0 && chosen != i;
        boolean lit = i == chosen || i == hover && isPickable(i);
        String number = String.valueOf(count.number());
        g.setFont(StudyUi.font(number, true, StudyUi.HUGE));
        Color color = count.number() == 0 ? StudyUi.MUTED : count.color();
        g.setColor(away && i != hover ? StudyUi.mix(color, StudyUi.SURFACE, 0.6) : color);
        g.drawString(number, i * each, 46f);
        g.setFont(StudyUi.font(count.word(), false, StudyUi.BODY));
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(lit ? StudyUi.TEXT : StudyUi.MUTED);
        String word = StudyUi.fit(metrics, count.word(), each - 6);
        g.drawString(word, i * each + 1f, 70f);
        if (i == chosen) g.fillRect(i * each + 1, 77, metrics.stringWidth(word), 2);
      }
    } finally {
      g.dispose();
    }
  }
}
