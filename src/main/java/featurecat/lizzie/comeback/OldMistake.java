package featurecat.lizzie.comeback;

import featurecat.lizzie.mygames.MyGame;
import java.time.LocalDate;

/**
 * A mistake the player made in a game of their own.
 *
 * @param day when the game was played
 * @param number the move's number in it
 * @param played the move
 * @param lost the points it gave away
 */
public record OldMistake(MyGame game, LocalDate day, int number, String played, double lost) {
  /** What answers about it are kept under. */
  public String id() {
    return game.id() + ":" + number;
  }
}
