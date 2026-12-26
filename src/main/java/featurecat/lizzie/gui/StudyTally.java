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
final class StudyTally extends StudyPart implements StudyColumn.ByWidth {
  private static final int HEIGHT = 84;

  /** Of the numbers with their words beside them. */
  private static final int LOW = 44;

  /**
   * @param meaning the word explained in a sentence, for those who point at it; may be null
   */
  record Count(int number, String word, Color color, String meaning) {}

  private final IntConsumer picked;
  private final boolean low;
  private List<Count> counts = List.of();
  private int chosen = -1;
  private int hover = -1;

  /**
   * @param picked hears the place of the count that was clicked
   */
  StudyTally(IntConsumer picked) {
    this(picked, false);
  }

  /**
   * @param low whether the words stand beside their numbers where there is room, to save height
   */
  StudyTally(IntConsumer picked, boolean low) {
    this.picked = picked;
    this.low = low;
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
    if (low) revalidate();
    repaint();
  }

  /** Whether every number has room for its word beside it. */
  private boolean isBeside(int width) {
    if (!low || counts.isEmpty()) return false;
    int each = width / counts.size();
    return counts.stream().allMatch(count -> besideWidth(count) <= each - 6);
  }

  private int besideWidth(Count count) {
    return wordAt(count)
        + getFontMetrics(StudyUi.font(count.word(), false, StudyUi.BODY)).stringWidth(count.word());
  }

  /** Where the word starts beside its number. */
  private int wordAt(Count count) {
    String number = String.valueOf(count.number());
    return getFontMetrics(StudyUi.font(number, true, LOW)).stringWidth(number) + 8;
  }

  @Override
  public int heightFor(int width) {
    return isBeside(width) ? LOW : HEIGHT;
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
    return new Dimension(300, heightFor(getWidth() > 0 ? getWidth() : 300));
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (counts.isEmpty()) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      int each = getWidth() / counts.size();
      boolean beside = isBeside(getWidth());
      for (int i = 0; i < counts.size(); i++) {
        Count count = counts.get(i);
        boolean away = chosen >= 0 && chosen != i;
        boolean lit = i == chosen || i == hover && isPickable(i);
        String number = String.valueOf(count.number());
        g.setFont(StudyUi.font(number, true, beside ? LOW : StudyUi.HUGE));
        Color color = count.number() == 0 ? StudyUi.MUTED : count.color();
        g.setColor(away && i != hover ? StudyUi.mix(color, StudyUi.SURFACE, 0.6) : color);
        g.drawString(number, i * each, beside ? 36f : 46f);
        g.setFont(StudyUi.font(count.word(), false, StudyUi.BODY));
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(lit ? StudyUi.TEXT : StudyUi.MUTED);
        int x = i * each + (beside ? wordAt(count) : 1);
        String word = beside ? count.word() : StudyUi.fit(metrics, count.word(), each - 6);
        g.drawString(word, (float) x, beside ? 36f : 70f);
        if (i == chosen) g.fillRect(x, beside ? 42 : 77, metrics.stringWidth(word), 2);
      }
    } finally {
      g.dispose();
    }
  }
}
