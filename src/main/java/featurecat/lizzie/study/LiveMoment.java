package featurecat.lizzie.study;

import java.util.Optional;

/**
 * A moment of a game being played that is worth calling somebody to the board for.
 *
 * @param points what the one good move is worth over any other, or what the last move gave away
 * @param turned the last move changed the game; else the next one decides it
 */
public record LiveMoment(double points, boolean turned) {
  /** A move that gives this much away, and as much of the win, changes the game. */
  static final double TURN = 4.0;

  static final double TURN_WINRATE = 0.12;

  /** KataGo's instinct plays such a move more often than this: nothing to wait for. */
  private static final double OBVIOUS = 0.7;

  /** A second move tried less often than this has no reliable score. */
  private static final int LOOKED = 4;

  /** The opening's choices are matters of taste. */
  private static final int OPENING = 20;

  /**
   * What the position after move {@code number} is, if anything.
   *
   * @param before KataGo on the position before the last move, or null when unknown
   * @param now KataGo on the position now
   */
  public static Optional<LiveMoment> of(int number, StudyAnswer before, StudyAnswer now) {
    if (number < OPENING) return Optional.empty();
    double gap = gap(now);
    if (before != null) {
      double lost = before.bestLead() + now.bestLead();
      double won = before.bestWinrate() + now.bestWinrate() - 1;
      if (lost >= TURN && won >= TURN_WINRATE && lost > gap) {
        return Optional.of(new LiveMoment(lost, true));
      }
    }
    return gap > 0 ? Optional.of(new LiveMoment(gap, false)) : Optional.empty();
  }

  /** What the best move is worth over the second when it decides, else 0. */
  private static double gap(StudyAnswer now) {
    if (now.moves().size() < 2) return 0;
    StudyAnswer.Move best = now.moves().get(0);
    if (best.prior() >= OBVIOUS) return 0;
    double lead = Double.NEGATIVE_INFINITY;
    double winrate = 0;
    for (StudyAnswer.Move move : now.moves().subList(1, now.moves().size())) {
      if (move.visits() < LOOKED || !Double.isFinite(move.lead())) continue;
      lead = Math.max(lead, move.lead());
      winrate = Math.max(winrate, move.winrate());
    }
    double gap = best.lead() - lead;
    boolean decides =
        Double.isFinite(gap)
            && gap >= CriticalMoments.GAP
            && best.winrate() - winrate >= CriticalMoments.WINRATE_GAP;
    return decides ? gap : 0;
  }
}
