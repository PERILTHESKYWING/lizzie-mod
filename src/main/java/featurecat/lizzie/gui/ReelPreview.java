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

  /** Shows another version of the same film, from the picture that is on now. */
  void change(Reel next, ReelPainter painter) {
    int frame = reel == null ? 0 : place(next);
    boolean hold = held;
    show(next, painter);
    turnTo(frame);
    hold(hold);
  }

  /** The picture of {@code next} that is the one on show now; the first where it has none. */
  private int place(Reel next) {
    Moment told = reel.running(at);
    if (told == null) return at == 0 ? 0 : next.frames().size() - 1;
    for (Reel.Frame frame : next.frames()) {
      Moment moment = frame.moment();
      if (moment == null || moment.at() != told.at()) continue;
      return Math.min(next.frames().size() - 1, start(next, moment) + at - start(reel, told));
    }
    return 0;
  }

  /** The first picture of {@code moment}, which comes before the move it is about. */
  private static int start(Reel reel, Moment moment) {
    List<Reel.Frame> frames = reel.frames();
    int i = 0;
    while (i < frames.size() && frames.get(i).moment() != moment) i++;
    return Math.max(0, i - (moment.at() - moment.from()));
  }

  /** Goes on from the first picture of {@code moment}. */
  void jump(Moment moment) {
    if (reel.frames().stream().noneMatch(frame -> frame.moment() == moment)) return;
    turnTo(start(reel, moment));
    held = false;
    wait(at);
    repaint();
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
