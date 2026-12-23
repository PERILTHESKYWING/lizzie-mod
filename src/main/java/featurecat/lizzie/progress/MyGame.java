package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameRating;
import java.time.LocalDate;

/**
 * One graded game from the player's own side.
 *
 * @param day when it was played, or null when the record has no date
 * @param opponentLevel the opponent's level at the time, NaN when they are nobody
 * @param opponentGames graded games the opponent has
 * @param outcome 1 won, -1 lost, 0 unknown or drawn
 * @param result the record's own words ("B+3.5")
 * @param shown the level the player showed in this game
 * @param before their level before it
 * @param after their level after it
 * @param sd how unsure {@code after} is
 */
public record MyGame(
    int id,
    LocalDate day,
    String opponent,
    double opponentLevel,
    int opponentGames,
    boolean black,
    int outcome,
    String result,
    double shown,
    double before,
    double after,
    double sd,
    int points,
    GameRating rating) {

  public boolean won() {
    return outcome > 0;
  }

  public GameRating.Side side() {
    return black ? rating.black() : rating.white();
  }
}
