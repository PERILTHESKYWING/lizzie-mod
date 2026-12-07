package featurecat.lizzie.training;

/**
 * Grill Me's judgement of one answer.
 *
 * @param move the answer, such as "Q16"
 * @param winrateLoss win rate it gives away against the engine's best move, in percentage points,
 *     never negative
 * @param scoreLoss points it gives away, never negative, NaN when the engine reported no score
 * @param bestMove the engine's choice in the puzzle position, null when unknown
 * @param playedBest whether the answer is the engine's choice
 * @param gameMove whether the answer is the blunder played in the game
 * @param visits the visits the judgement rests on
 * @param byPoints whether the game was decided, so points lost (not win rate) rated the answer
 */
public record GrillGrade(
    String move,
    GrillVerdict verdict,
    double winrateLoss,
    double scoreLoss,
    String bestMove,
    boolean playedBest,
    boolean gameMove,
    int visits,
    boolean byPoints) {

  public boolean hasScore() {
    return Double.isFinite(scoreLoss);
  }
}
