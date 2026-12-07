package featurecat.lizzie.training;

/**
 * When the search of the position after an answer is far enough along to judge it by. The search
 * runs in the normal analysis engine while the panel waits; a slow engine, or one whose analysis is
 * capped below the target, is judged with what it reached once it stops gaining.
 */
public final class GrillCheck {
  public enum State {
    /** Keep searching. */
    WAITING,
    /** Judge now. */
    READY,
    /** The engine is not searching: nothing to judge by. */
    NO_ENGINE
  }

  /** Never judge with fewer visits: the value would be mostly noise. */
  public static final int MIN_VISITS = 50;

  /** The target follows the puzzle position's own search, within these bounds. */
  static final int MIN_TARGET = 200;

  static final int MAX_TARGET = 800;

  /** With at least {@link #MIN_VISITS}, judge after this long even below the target. */
  static final long SETTLE_MILLIS = 12_000;

  /** With at least {@link #MIN_VISITS}, judge once the visits stopped growing for this long. */
  static final long STALL_MILLIS = 2_500;

  /** Give up when the engine has not reached {@link #MIN_VISITS} after this long. */
  static final long GIVE_UP_MILLIS = 30_000;

  private GrillCheck() {}

  /** Visits to search the position after the answer with, given the puzzle position's. */
  public static int targetVisits(int beforeVisits) {
    return Math.max(MIN_TARGET, Math.min(MAX_TARGET, beforeVisits));
  }

  /**
   * @param visits the search's visits so far
   * @param target from {@link #targetVisits}
   * @param elapsedMillis since the answer was played
   * @param sinceGainMillis since the visits last grew (or since the answer, before any visits)
   */
  public static State state(int visits, int target, long elapsedMillis, long sinceGainMillis) {
    if (visits >= target) {
      return State.READY;
    }
    if (visits >= MIN_VISITS
        && (elapsedMillis >= SETTLE_MILLIS || sinceGainMillis >= STALL_MILLIS)) {
      return State.READY;
    }
    if (visits < MIN_VISITS && elapsedMillis >= GIVE_UP_MILLIS) {
      return State.NO_ENGINE;
    }
    return State.WAITING;
  }

  /** How far along the check is, 0 to 1, for the progress bar. */
  public static double progress(int visits, int target) {
    return target <= 0 ? 1 : Math.max(0, Math.min(1, visits / (double) target));
  }
}
