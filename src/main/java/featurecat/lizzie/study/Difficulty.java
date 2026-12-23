package featurecat.lizzie.study;

/** How hard the right move was to find for a player of some rank. */
public enum Difficulty {
  /** The rank usually finds it: attention, not knowledge. */
  SLIP,
  /** The rank finds it now and then: the mistakes worth training. */
  STRETCH,
  /** The rank hardly ever finds it: nothing to blame oneself for. */
  BEYOND,
  /** The human network has no clear idea of the position, so nothing is claimed. */
  UNCLEAR;

  /** Found at least this often, the right move is one the rank knows. */
  public static final double KNOWN = 0.45;

  /** Found less often than this, it is beyond the rank. */
  public static final double SELDOM = 0.12;

  public static Difficulty of(StudyMove move, HumanView view) {
    if (move.choices().isEmpty() || !view.hasOpinion()) return UNCLEAR;
    double found = move.foundBy(view);
    return found >= KNOWN ? SLIP : found >= SELDOM ? STRETCH : BEYOND;
  }
}
