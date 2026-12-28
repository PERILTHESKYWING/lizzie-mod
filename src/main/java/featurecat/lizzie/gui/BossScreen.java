package featurecat.lizzie.gui;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.JComponent;

/**
 * Plays films over the stage. A click goes to the next shot and never reaches what lies below; the
 * last one, one on the film's own word for it, or {@link #skip}, ends the film.
 */
final class BossScreen extends JComponent {
  private final BossFilm.Screen screen;
  private final BossSound sound;
  private final StudyMotion motion = new StudyMotion();
  private BossFilm film;
  private Runnable done = () -> {};
  private double from;
  private double now;
  private int heard;

  BossScreen(BossFilm.Screen screen, BossSound sound) {
    this.screen = screen;
    this.sound = sound;
    setVisible(false);
    addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            Rectangle leave = film == null ? null : film.skip(screen.view());
            if (leave != null && leave.contains(event.getPoint())) skip();
            else next();
          }
        });
  }

  /**
   * While a film plays nothing below it has to be painted: the film's screen knows how it looks.
   */
  @Override
  public boolean isOpaque() {
    return film != null && film.isOnStage();
  }

  boolean isPlaying() {
    return film != null;
  }

  /** The film on show, or null. */
  BossFilm film() {
    return film;
  }

  void play(BossFilm next, Runnable done) {
    end(false);
    film = next;
    this.done = done;
    heard = 0;
    screen.playing(next);
    setVisible(true);
    playFrom(0);
  }

  private void playFrom(double start) {
    from = start;
    now = start;
    List<BossFilm.Cue> cues = film.cues();
    while (heard < cues.size() && cues.get(heard).at() < start) heard++;
    int left = Math.max(1, (int) Math.round(film.millis() - start));
    motion.play(left, t -> at(from + t * left), () -> end(true));
  }

  private void at(double moment) {
    if (film == null) return;
    now = moment;
    List<BossFilm.Cue> cues = film.cues();
    while (heard < cues.size() && cues.get(heard).at() <= now) {
      sound.play(cues.get(heard++).sound());
    }
    repaint();
  }

  /** The next shot, or the end after the last one. */
  void next() {
    if (film == null) return;
    for (int shot : film.shots()) {
      if (shot > now + 1) {
        playFrom(shot);
        return;
      }
    }
    skip();
  }

  void skip() {
    end(true);
  }

  private void end(boolean tell) {
    if (film == null) return;
    motion.stop();
    film = null;
    setVisible(false);
    screen.playing(null);
    Runnable then = done;
    done = () -> {};
    if (tell) then.run();
  }

  /** A moment of the film as a still picture, for tests and pictures. */
  void show(BossFilm still, double moment) {
    motion.stop();
    film = still;
    now = moment;
    heard = Integer.MAX_VALUE;
    screen.playing(still);
    setVisible(true);
    repaint();
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (film == null) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      if (film.isOnStage()) screen.behind(g);
      film.paint(g, screen, now);
    } finally {
      g.dispose();
    }
  }
}
