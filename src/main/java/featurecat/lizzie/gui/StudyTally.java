package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.List;
import javax.swing.JComponent;

/** A few big numbers beside each other, each with the word it counts under it. */
final class StudyTally extends JComponent {
  record Count(int number, String word, Color color) {}

  private List<Count> counts = List.of();

  void show(List<Count> counts) {
    if (counts.equals(this.counts)) return;
    this.counts = List.copyOf(counts);
    StringBuilder name = new StringBuilder();
    for (Count count : counts) {
      name.append(count.number()).append(' ').append(count.word()).append(' ');
    }
    getAccessibleContext().setAccessibleName(name.toString().trim());
    repaint();
  }

  List<Count> counts() {
    return counts;
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(300, 78);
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
        String number = String.valueOf(count.number());
        g.setFont(StudyUi.font(number, true, StudyUi.HUGE));
        g.setColor(count.number() == 0 ? StudyUi.LINE : count.color());
        g.drawString(number, i * each, 46f);
        g.setFont(StudyUi.font(count.word(), false, StudyUi.BODY));
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(StudyUi.MUTED);
        g.drawString(StudyUi.fit(metrics, count.word(), each - 6), i * each + 1f, 70f);
      }
    } finally {
      g.dispose();
    }
  }
}
