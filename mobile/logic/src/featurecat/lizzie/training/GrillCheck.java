package featurecat.lizzie.training;

/**
 * The phone's stand-in for the desktop's {@code GrillCheck}: the same rules, with the depth of
 * whoever thinks. A computer searches as deep as on the desktop, the phone alone less.
 */
public final class GrillCheck {
  public enum State {
    WAITING,
    READY,
    NO_ENGINE
  }

  public static int MIN_VISITS = 50;

  static final long SETTLE_MILLIS = 12_000;
  static final long STALL_MILLIS = 2_500;
  static final long GIVE_UP_MILLIS = 30_000;

  private static int minTarget = 200;
  private static int maxTarget = 800;

  private GrillCheck() {}

  /** Never judge below {@code least} visits; search with {@code low} to {@code high}. */
  public static void pace(int least, int low, int high) {
    MIN_VISITS = least;
    minTarget = low;
    maxTarget = high;
  }

  public static int targetVisits(int beforeVisits) {
    return Math.max(minTarget, Math.min(maxTarget, beforeVisits));
  }

  public static State state(int visits, int target, long elapsedMillis, long sinceGainMillis) {
    if (visits >= target) return State.READY;
    if (visits >= MIN_VISITS
        && (elapsedMillis >= SETTLE_MILLIS || sinceGainMillis >= STALL_MILLIS)) {
      return State.READY;
    }
    return visits < MIN_VISITS && elapsedMillis >= GIVE_UP_MILLIS ? State.NO_ENGINE : State.WAITING;
  }

  public static double progress(int visits, int target) {
    return target <= 0 ? 1 : Math.max(0, Math.min(1, visits / (double) target));
  }
}
