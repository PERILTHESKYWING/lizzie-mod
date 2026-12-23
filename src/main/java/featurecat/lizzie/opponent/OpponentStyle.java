package featurecat.lizzie.opponent;

/**
 * The character of the AI in a coaching game: which of the moves that players of its rank play it
 * likes more. Its strength stays with the level: with every style {@link StyleWeights} keeps good
 * moves as likely as they are for the rank, and mistakes too.
 *
 * <p>A new style is a class of its own and one line in {@link OpponentStyles}.
 */
public interface OpponentStyle {
  /** The name the style is saved under and its texts are found by; lower case, never changed. */
  String id();

  /**
   * How much this opponent likes each option of {@code turn}, in their order: 1 leaves a move as
   * likely as it is for any player of the rank, 2 makes it twice as likely, 0.5 half as likely.
   * Called on the game's worker thread, so it may block on {@link Turn#lookahead()}.
   */
  double[] appeal(Turn turn);

  /** Points a move may lose and still count as a good one, which the style may pick freely. */
  default double goodUpTo(Turn turn) {
    return 2.0;
  }
}
