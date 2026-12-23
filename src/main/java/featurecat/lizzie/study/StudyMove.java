package featurecat.lizzie.study;

import java.util.List;
import java.util.OptionalDouble;

/**
 * A move of the analysed game and what the analysis found in the position before it.
 *
 * @param number the move's number in the game
 * @param played the move, such as "Q16"
 * @param pointsLost what it gave away against the best move, in points, never negative
 * @param lead the lead with the best move, for the player to move
 * @param winrate the chance to win with the best move, from 0 to 1
 * @param winrateLost what the move took off that chance, never negative
 * @param choices the moves the engine looked at closely, best first
 * @param before the position before the move
 */
public record StudyMove(
    int number,
    boolean black,
    String played,
    double pointsLost,
    double lead,
    double winrate,
    double winrateLost,
    List<Choice> choices,
    StudyQuery before) {

  /** A move the engine searched and the points it gives away against the best one. */
  public record Choice(String move, double pointsLost) {}

  /** A move that gives away no more than this is as good as the best for a human. */
  public static final double AS_GOOD = 1.0;

  public StudyMove {
    choices = List.copyOf(choices);
  }

  /** The engine's move. */
  public String best() {
    return choices.isEmpty() ? null : choices.get(0).move();
  }

  /** What {@code move} gives away, when the engine looked at it closely. */
  public OptionalDouble lossOf(String move) {
    return choices.stream()
        .filter(c -> c.move().equalsIgnoreCase(move))
        .mapToDouble(Choice::pointsLost)
        .findFirst();
  }

  /** How often players with this view find a move as good as the best one. */
  public double foundBy(HumanView view) {
    double found = 0;
    for (Choice choice : choices) {
      if (choice.pointsLost() <= AS_GOOD) found += view.share(choice.move());
    }
    return Math.min(1, found);
  }
}
