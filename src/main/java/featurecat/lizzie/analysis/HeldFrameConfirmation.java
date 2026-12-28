package featurecat.lizzie.analysis;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Gives a held board picture its second look.
 *
 * <p>A picture that contradicts the game is held until it comes a second time, so that one misread
 * picture does not throw the game away. But the tool sends every changed board just once (before
 * its version 3.1.3 always, and for a one-time sync still), so the second time never came and the
 * board stayed as it was. When nothing newer arrives for a while, the same picture is therefore
 * handed over again.
 *
 * <p>Belongs to the one thread that reads the tool's output.
 */
final class HeldFrameConfirmation {
  /** Whether the tool has sent something that was not read yet. */
  interface Input {
    boolean ready() throws IOException;
  }

  private static final long POLL_MILLIS = 20;
  private static final String[] FRAME_LINES = {
    "re=",
    "foxMoveNumber",
    "lastMoveSource ",
    "syncPlatform ",
    "roomToken ",
    "liveTitleMove ",
    "record"
  };

  private final Consumer<String> parser;
  private final LongSupplier heldWaitMillis;
  private final List<String> frame = new ArrayList<>();

  /**
   * @param parser takes the lines of the picture again
   * @param heldWaitMillis how long to wait for a newer picture; negative when none is held
   */
  HeldFrameConfirmation(Consumer<String> parser, LongSupplier heldWaitMillis) {
    this.parser = parser;
    this.heldWaitMillis = heldWaitMillis;
  }

  /** Call after each parsed line; at the end of a held picture it waits and repeats it. */
  void afterLine(String line, Input input) {
    String text = line.trim();
    if (text.startsWith("start") || text.equals("clear")) {
      frame.clear();
      return;
    }
    if (!text.equals("end")) {
      if (belongsToFrame(line)) frame.add(line);
      return;
    }
    List<String> lines = new ArrayList<>(frame);
    frame.clear();
    long wait = heldWaitMillis.getAsLong();
    if (wait < 0 || lines.isEmpty() || !staysQuiet(input, wait)) {
      return;
    }
    lines.add(line);
    lines.forEach(parser);
  }

  private static boolean belongsToFrame(String line) {
    for (String start : FRAME_LINES) {
      if (line.startsWith(start)) return true;
    }
    return false;
  }

  private static boolean staysQuiet(Input input, long millis) {
    long until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
    try {
      while (!input.ready()) {
        long left = TimeUnit.NANOSECONDS.toMillis(until - System.nanoTime());
        if (left <= 0) return true;
        Thread.sleep(Math.min(left, POLL_MILLIS));
      }
      return false;
    } catch (IOException e) {
      // The tool is gone; the reader finds out by itself.
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }
}
