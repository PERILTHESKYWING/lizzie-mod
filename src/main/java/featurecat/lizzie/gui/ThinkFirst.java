package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.swing.Timer;

/**
 * Hides the engine's moves for a few seconds in every new position, so the player looks at the
 * board first. Off until the player turns it on; a jump to a critical moment hides them once in
 * any case.
 */
final class ThinkFirst {
  static final String KEY = "think-first";
  static final int SECONDS = 5;

  private final StudySettings settings;
  private final Supplier<BoardHistoryNode> current;
  private final BooleanSupplier busy;
  private final Consumer<Boolean> hold;
  private final LongSupplier clock;
  private final Timer over;

  private BoardHistoryNode seen;
  private long until;
  private boolean holding;

  /**
   * @param busy another mode decides what the board shows
   * @param hold hides the engine's moves on true, gives them back on false, and redraws
   */
  ThinkFirst(
      StudySettings settings,
      Supplier<BoardHistoryNode> current,
      BooleanSupplier busy,
      Consumer<Boolean> hold,
      LongSupplier clock) {
    this.settings = settings;
    this.current = current;
    this.busy = busy;
    this.hold = hold;
    this.clock = clock;
    over = new Timer(SECONDS * 1000, event -> tick());
    over.setRepeats(false);
  }

  boolean isOn() {
    return settings.on(KEY, false);
  }

  void setOn(boolean on) {
    settings.put(KEY, on);
    if (on) think();
    else reveal();
  }

  boolean isHolding() {
    return holding;
  }

  /** The window was refreshed: a new position starts the time anew. */
  void look() {
    BoardHistoryNode now = current.get();
    if (now == seen) return;
    seen = now;
    if (busy.getAsBoolean()) {
      reveal();
      return;
    }
    if (isOn()) think();
    else if (holding) reveal();
  }

  /** Hides the engine's moves in the position on the board for the time to think. */
  void think() {
    seen = current.get();
    until = clock.getAsLong() + SECONDS * 1000L;
    over.restart();
    if (holding) return;
    holding = true;
    hold.accept(true);
  }

  /** Shows the engine's moves at once. */
  void reveal() {
    over.stop();
    if (!holding) return;
    holding = false;
    hold.accept(false);
  }

  void tick() {
    if (clock.getAsLong() >= until) reveal();
    else over.restart();
  }
}
