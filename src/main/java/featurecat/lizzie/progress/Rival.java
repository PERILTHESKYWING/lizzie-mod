package featurecat.lizzie.progress;

import java.util.List;

/**
 * Someone the player can meet in a league: a player of the library with their own graded games.
 *
 * @param level their level now
 * @param games their games, oldest first
 */
public record Rival(String id, String name, double level, List<Game> games) {
  /**
   * @param points what the game earned, by the rules the player's own games go by
   * @param against the opponent's name
   */
  public record Game(int points, boolean won, String against) {}

  public Rival {
    games = List.copyOf(games);
  }
}
