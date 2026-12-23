package featurecat.lizzie.opponent;

import featurecat.lizzie.training.PositionReview;
import java.util.List;
import java.util.Map;

/** Lets a style ask the engine what the player would face after one of the AI's moves. */
@FunctionalInterface
public interface Lookahead {
  /** An engine without time for questions. */
  Lookahead NONE = moves -> Map.of();

  /**
   * Reviews the positions after each of {@code moves}, from the player's side and with the odds of
   * players of their rank. A move is missing when the engine had no time for it. Blocks.
   */
  Map<String, PositionReview> after(List<String> moves);
}
