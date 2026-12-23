package featurecat.lizzie.gui;

import java.util.function.DoubleConsumer;
import java.util.function.LongSupplier;
import javax.swing.Timer;

/**
 * One short movement of a study view: it tells its listener how far it is, from 0 to 1, and stops
 * its timer at the end, so nothing runs while nothing moves.
 */
final class StudyMotion {
  private static final int FRAME_MILLIS = 16;

  private final LongSupplier clock;
  private final Timer timer;
  private DoubleConsumer frame = t -> {};
  private Runnable end = () -> {};
  private long startedAt;
  private int millis;

  StudyMotion() {
    this(System::currentTimeMillis);
  }

  StudyMotion(LongSupplier clock) {
    this.clock = clock;
    this.timer = new Timer(FRAME_MILLIS, event -> tick());
  }

  /** Starts a movement of {@code millis}; one still running is dropped where it is. */
  void play(int millis, DoubleConsumer frame, Runnable end) {
    this.millis = Math.max(1, millis);
    this.frame = frame;
    this.end = end;
    startedAt = clock.getAsLong();
    frame.accept(0);
    timer.start();
  }

  void play(int millis, DoubleConsumer frame) {
    play(millis, frame, () -> {});
  }

  void stop() {
    timer.stop();
  }

  /** Ends the movement at once, as if it had run through. */
  void finish() {
    if (!timer.isRunning()) return;
    startedAt = clock.getAsLong() - millis;
    tick();
  }

  boolean isRunning() {
    return timer.isRunning();
  }

  void tick() {
    double t = Math.min(1, (clock.getAsLong() - startedAt) / (double) millis);
    if (t >= 1) timer.stop();
    frame.accept(t);
    if (t >= 1) {
      Runnable ended = end;
      end = () -> {};
      ended.run();
    }
  }

  /** Fast at first, then settling: how things a hand moves come to rest. */
  static double settle(double t) {
    double left = 1 - t;
    return 1 - left * left * left;
  }

  /** The part of the movement between {@code from} and {@code to}, as 0 to 1. */
  static double part(double t, double from, double to) {
    return Math.max(0, Math.min(1, (t - from) / (to - from)));
  }
}
