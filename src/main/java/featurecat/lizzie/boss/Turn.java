package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GoPosition;
import java.util.List;

/**
 * One move of the player's and what it did.
 *
 * @param before the board it was played on
 * @param point where, {@link GoPosition#PASS} for a pass
 * @param then what KataGo made of the position before it
 * @param now and after it
 * @param lost the points it cost against the best move, never below 0
 * @param best the best move, such as "Q16"
 * @param line what KataGo expected from the best move on, that move first
 * @param answer what KataGo expects now, the boss's move first: how a bad move is punished
 */
public record Turn(
    GoPosition before,
    int point,
    Reading then,
    Reading now,
    double lost,
    String best,
    List<String> line,
    List<String> answer,
    Grade grade) {
  public Turn {
    line = List.copyOf(line);
    answer = List.copyOf(answer);
  }
}
