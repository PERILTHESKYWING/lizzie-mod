package featurecat.lizzie.opponent;

import java.util.List;

/**
 * What an {@link OpponentStyle} sees when it is the AI's turn.
 *
 * @param board the position
 * @param options the moves the AI may play, passes left out
 * @param lead the AI's lead in points with its best move, NaN when unknown
 * @param lookahead what the player would face after a move
 */
public record Turn(
    OpponentBoard board, List<MoveOption> options, double lead, Lookahead lookahead) {
  public Turn {
    options = List.copyOf(options);
  }
}
