package featurecat.lizzie.gui;

import java.util.function.LongSupplier;

/** The time both sides of an AI Coach game have used. One side's clock runs at a time, or none. */
final class CoachClock {
  enum Side {
    HUMAN,
    AI,
    /** The game is over or being counted, or waits for the AI to be asked again. */
    NOBODY
  }

  private final LongSupplier millis;
  private final long[] used = new long[Side.values().length];
  private Side running = Side.NOBODY;
  private long since;

  CoachClock(LongSupplier millis) {
    this.millis = millis;
  }

  /** Stops the clock that runs and starts {@code side}'s. */
  void run(Side side) {
    long now = millis.getAsLong();
    used[running.ordinal()] += Math.max(0L, now - since);
    running = side;
    since = now;
  }

  long elapsed(Side side) {
    long current = running == side ? Math.max(0L, millis.getAsLong() - since) : 0L;
    return used[side.ordinal()] + current;
  }
}
