package featurecat.lizzie.gui;

import featurecat.lizzie.highlights.Moment;
import featurecat.lizzie.highlights.Reel;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.Timer;

/** The film running in the study column; a click stops it or lets it go on. */
final class ReelPreview extends StudyPart implements StudyColumn.ByWidth {
  private final Timer next = new Timer(0, event -> step());
  private final Consumer<Moment> running;
  private Reel reel;
  private ReelPainter painter;
  private int at;
  private boolean held;

  /**
   * @param running told the moment that runs whenever the picture changes, or null for none
   */
  ReelPreview(Consumer<Moment> running) {
    this.running = running;
    next.setRepeats(false);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            if (event.getButton() == MouseEvent.BUTTON1) hold(!held);
          }
        });
  }

  void show(Reel reel, ReelPainter painter) {
    this.reel = reel;
    this.painter = painter;
    held = false;
    turnTo(0);
    wait(at);
    StudyPanel.refresh(this);
  }

  /** Goes on from the first picture of {@code moment}. */
  void jump(Moment moment) {
    List<Reel.Frame> frames = reel.frames();
    for (int i = 0; i < frames.size(); i++) {
      if (frames.get(i).moment() != moment) continue;
      turnTo(Math.max(0, i - (moment.at() - moment.from())));
      held = false;
      wait(at);
      repaint();
      return;
    }
  }

  private void turnTo(int frame) {
    at = frame;
    running.accept(reel.running(frame));
  }

  void hold(boolean value) {
    held = value;
    if (reel == null) return;
    if (held) next.stop();
    else wait(at);
  }

  void stop() {
    next.stop();
  }

  boolean isRunning() {
    return next.isRunning();
  }

  int at() {
    return at;
  }

  private void wait(int frame) {
    next.setInitialDelay(reel.frames().get(frame).millis());
    next.restart();
  }

  void step() {
    if (reel == null || !isDisplayable()) return; // nobody sees it
    turnTo((at + 1) % reel.frames().size());
    repaint();
    if (!held) wait(at);
  }

  @Override
  public int heightFor(int width) {
    return reel == null ? 0 : ReelPainter.size(width).height;
  }

  @Override
  public Dimension getPreferredSize() {
    int width = getWidth() > 0 ? getWidth() : 300;
    return new Dimension(width, heightFor(width));
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (reel == null) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      painter.paint(g, getWidth(), reel.frames().get(at));
    } finally {
      g.dispose();
    }
  }
}
