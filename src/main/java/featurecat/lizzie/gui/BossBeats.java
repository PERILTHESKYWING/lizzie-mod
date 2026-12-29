package featurecat.lizzie.gui;

import java.util.ArrayDeque;
import java.util.Deque;
import javax.swing.Timer;

/** Things that happen one after the other on the event thread, each after a pause of its own. */
final class BossBeats {
  private record Beat(int pause, Runnable what) {}

  private final Deque<Beat> beats = new ArrayDeque<>();
  private Beat waiting;
  private Timer timer;

  /** Adds something {@code pause} milliseconds after what was added before it. */
  BossBeats then(int pause, Runnable what) {
    beats.add(new Beat(pause, what));
    if (timer == null) next();
    return this;
  }

  private void next() {
    Beat beat = beats.poll();
    waiting = beat;
    if (beat == null) {
      timer = null;
      return;
    }
    timer =
        new Timer(
            beat.pause(),
            event -> {
              Timer own = timer;
              beat.what().run();
              // What just happened may have cleared everything and begun anew.
              if (timer == own) next();
            });
    timer.setRepeats(false);
    timer.start();
  }

  boolean isEmpty() {
    return timer == null;
  }

  /** Forgets everything that has not happened yet. */
  void clear() {
    beats.clear();
    if (timer != null) timer.stop();
    timer = null;
  }

  /** Lets everything happen at once, for tests and for a player in a hurry. */
  void finish() {
    while (timer != null) {
      Beat now = waiting;
      timer.stop();
      Timer own = timer;
      now.what().run();
      if (timer == own) next();
    }
  }
}
