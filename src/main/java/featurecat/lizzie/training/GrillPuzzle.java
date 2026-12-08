package featurecat.lizzie.training;

/**
 * One blunder of the reviewed game that Grill Me asks the player to improve on.
 *
 * @param moveNumber the number of the blunder in the game; the puzzle is the position before it
 * @param black whether Black played the blunder, so Black is to play in the puzzle
 * @param gameMove the blunder, such as "D4"
 * @param gameWinrateLoss the win rate the blunder gave away, in percentage points, never negative
 * @param gameScoreLoss the points it gave away, NaN when the engine reported no score
 */
public record GrillPuzzle(
    int moveNumber, boolean black, String gameMove, double gameWinrateLoss, double gameScoreLoss) {

  public boolean hasScore() {
    return Double.isFinite(gameScoreLoss);
  }
}
