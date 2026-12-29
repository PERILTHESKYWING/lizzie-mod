package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.HierarchyBoundsAdapter;
import java.awt.event.HierarchyEvent;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.JPanel;

/**
 * A small card in the corner of the window with one thing to say and two answers. It rises once and
 * then stays until it is answered, in its corner also when the window changes its size or a panel
 * comes or goes beside the board.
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

  /** Where it was put into the corner last. */
  private Rectangle window;

  /** What was left of the window beside and below the card. */
  private int right;

  private int below;

  StudyCard() {
    super(new java.awt.BorderLayout());
    setOpaque(false);
    setVisible(false);
    setBorder(BorderFactory.createEmptyBorder(16, 0, 14, 0));
    add(column, java.awt.BorderLayout.CENTER);
    addHierarchyBoundsListener(
        new HierarchyBoundsAdapter() {
          @Override
          public void ancestorResized(HierarchyEvent event) {
            if (isVisible() && event.getChanged() == getParent()) stayInCorner();
          }
        });
  }

  private void stayInCorner() {
    motion.stop();
    setLocation(
        getParent().getWidth() - right - WIDTH, getParent().getHeight() - below - getHeight());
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
    Rectangle rest = place(window);
    boolean there = isVisible();
    setVisible(true);
    revalidate();
    if (there) return;
    motion.play(
        RISE_MILLIS,
        t -> setLocation(rest.x, rest.y + (int) Math.round(RISE * (1 - StudyMotion.settle(t)))));
  }

  /** The window was refreshed: what the card has for itself may have changed. */
  void follow(Supplier<Rectangle> space) {
    if (!isVisible()) return;
    Rectangle now = space.get();
    if (now == null || now.width <= 0 || now.equals(window)) return;
    motion.stop();
    place(now);
  }

  private Rectangle place(Rectangle window) {
    this.window = new Rectangle(window);
    int height = column.heightFor(WIDTH) + 30;
    // a phone is hardly wider than the card
    int edge = Math.min(EDGE, (window.width - WIDTH) / 2);
    Rectangle rest =
        new Rectangle(
            window.x + window.width - WIDTH - edge,
            window.y + window.height - height - edge,
            WIDTH,
            height);
    if (getParent() != null) {
      right = getParent().getWidth() - rest.x - rest.width;
      below = getParent().getHeight() - rest.y - rest.height;
    }
    setBounds(rest);
    return rest;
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
