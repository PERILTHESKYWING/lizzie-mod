package featurecat.lizzie.opponent;

/**
 * Applies a style's likings to the odds of the moves. A style changes which move is played, not how
 * well: a move that gives away more than {@link #FREE_POINTS} is never favoured, a liking is worth
 * at most {@link #MOST} either way, and the moves keep their total, so that the odds of passing
 * stay as they were.
 */
public final class StyleWeights {
  static final double FREE_POINTS = 2.0;
  static final double MOST = 8.0;

  private StyleWeights() {}

  /**
   * @param weights the odds of the options of {@code turn}, in their order
   * @return the odds after the style has had its say
   */
  public static double[] apply(OpponentStyle style, Turn turn, double[] weights) {
    double[] appeal = style.appeal(turn);
    double before = 0.0;
    double after = 0.0;
    double[] changed = new double[weights.length];
    for (int i = 0; i < weights.length; i++) {
      double liking = i < appeal.length && Double.isFinite(appeal[i]) ? appeal[i] : 1.0;
      liking = Math.max(1.0 / MOST, Math.min(MOST, liking));
      MoveOption option = turn.options().get(i);
      if (!option.searched() || option.loss() > FREE_POINTS) {
        liking = Math.min(1.0, liking);
      }
      changed[i] = weights[i] * liking;
      before += weights[i];
      after += changed[i];
    }
    if (!(after > 0.0)) {
      return weights.clone();
    }
    for (int i = 0; i < changed.length; i++) {
      changed[i] *= before / after;
    }
    return changed;
  }
}
