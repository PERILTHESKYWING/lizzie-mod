package featurecat.lizzie.opponent;

/**
 * One move the AI may play, with values from its own side.
 *
 * @param move the point, such as "Q16"; never a pass
 * @param share how often players of the AI's rank play it, 0 to 1
 * @param visits KataGo's visits, 0 when the search did not look at it
 * @param scoreLead the AI's lead in points after the move, NaN when not searched
 * @param scoreStdev how open the score still is after the move, NaN when unknown: high in fights
 * @param loss points it gives away against the best move, never negative, NaN when not searched
 */
public record MoveOption(
    String move, double share, int visits, double scoreLead, double scoreStdev, double loss) {
  public boolean searched() {
    return visits > 0 && Double.isFinite(loss);
  }
}
