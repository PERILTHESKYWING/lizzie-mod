package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.swing.BorderFactory;
import javax.swing.JPanel;

/**
 * A small card in the corner of the window with one thing to say and two answers. It rises once and
 * then stays until it is answered.
 */
final class StudyCard extends JPanel {
  private static final int WIDTH = 330;
  private static final int EDGE = 18;
  private static final int RISE_MILLIS = 260;
  private static final int RISE = 22;

  private final StudyText title = new StudyText("", StudyUi.LARGE, true, StudyUi.TEXT);
  private final StudyText detail = StudyText.muted("");
  private final StudyColumn column = new StudyColumn(StudyUi.PAD);
  private final StudyMotion motion = new StudyMotion();
  private StudyButton agree;

  StudyCard() {
    super(new java.awt.BorderLayout());
    setOpaque(false);
    setVisible(false);
    setBorder(BorderFactory.createEmptyBorder(16, 0, 14, 0));
    add(column, java.awt.BorderLayout.CENTER);
  }

  /** Shows the card in the lower right corner of {@code window}. */
  void show(
      Rectangle window,
      String title,
      String detail,
      String yes,
      Runnable agreed,
      String no,
      Runnable refused) {
    this.title.setText(title);
    this.detail.setText(detail);
    column.clear();
    column.put(this.title, 0);
    if (!detail.isEmpty()) column.put(this.detail, 4);
    agree = StudyButton.main(yes, () -> answer(agreed));
    column.put(StudyRow.natural(20, agree, StudyButton.words(no, () -> answer(refused))), 14);
    int height = column.heightFor(WIDTH) + 30;
    Rectangle rest =
        new Rectangle(
            window.x + window.width - WIDTH - EDGE,
            window.y + window.height - height - EDGE,
            WIDTH,
            height);
    boolean there = isVisible();
    setBounds(rest);
    setVisible(true);
    revalidate();
    if (there) return;
    motion.play(
        RISE_MILLIS,
        t -> setLocation(rest.x, rest.y + (int) Math.round(RISE * (1 - StudyMotion.settle(t)))));
  }

  private void answer(Runnable then) {
    leave();
    then.run();
  }

  void leave() {
    motion.stop();
    setVisible(false);
  }

  StudyButton agree() {
    return agree;
  }

  String title() {
    return title.text();
  }

  String detail() {
    return detail.text();
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(WIDTH, column.heightFor(WIDTH) + 30);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      g.setColor(StudyUi.SURFACE);
      g.fillRoundRect(0, 0, getWidth(), getHeight(), 2 * StudyUi.ARC, 2 * StudyUi.ARC);
      g.setColor(StudyUi.LINE);
      g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 2 * StudyUi.ARC, 2 * StudyUi.ARC);
    } finally {
      g.dispose();
    }
  }
}
