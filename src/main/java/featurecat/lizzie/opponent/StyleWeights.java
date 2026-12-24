package featurecat.lizzie.opponent;

/**
 * Applies a style's likings to the odds of the moves. A style changes which move is played, not how
 * well: good moves, small mistakes and big ones each keep their share of the odds, and the style
 * only chooses among moves of the same kind. A liking is worth at most {@link #MOST} either way.
 */
public final class StyleWeights {
  /** A move that loses more than this is a big mistake. */
  static final double BIG_MISTAKE = 5.0;

  static final double MOST = 8.0;

  private StyleWeights() {}

  /**
   * @param weights the odds of the options of {@code turn}, in their order
   * @return the odds after the style has had its say
   */
  public static double[] apply(OpponentStyle style, Turn turn, double[] weights) {
    double[] appeal = style.appeal(turn);
    double good = style.goodUpTo(turn);
    double[] before = new double[3];
    double[] after = new double[3];
    double[] changed = new double[weights.length];
    for (int i = 0; i < weights.length; i++) {
      double liking = i < appeal.length && Double.isFinite(appeal[i]) ? appeal[i] : 1.0;
      changed[i] = weights[i] * Math.max(1.0 / MOST, Math.min(MOST, liking));
      int kind = kind(turn.options().get(i), good);
      before[kind] += weights[i];
      after[kind] += changed[i];
    }
    for (int i = 0; i < changed.length; i++) {
      int kind = kind(turn.options().get(i), good);
      changed[i] = after[kind] > 0.0 ? changed[i] * before[kind] / after[kind] : weights[i];
    }
    return changed;
  }

  /** 0 for a good move, 1 for a small mistake, 2 for a big one or a move the search did not see. */
  private static int kind(MoveOption option, double good) {
    if (!option.searched() || option.loss() > BIG_MISTAKE) {
      return 2;
    }
    return option.loss() > good ? 1 : 0;
  }
}
