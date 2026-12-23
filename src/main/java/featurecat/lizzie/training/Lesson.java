package featurecat.lizzie.training;

import java.util.HashMap;
import java.util.Map;

/**
 * What a position asks of the player: how often players of their rank find a good move in it, and
 * what the others lose.
 *
 * @param found how often a move within {@link #GOOD_POINTS} of the best one is played, 0 to 1
 * @param stake points the other moves lose on average, at most {@link #MAX_STAKE}
 */
public record Lesson(double found, double stake) {
  /** A move this close to the best one counts as found. */
  public static final double GOOD_POINTS = 1.0;

  static final double MAX_STAKE = 15.0;

  /** Moves the search did not look at are rare for the rank and count as this much worse. */
  private static final double UNSEARCHED_LOSS = 3.0;

  /** The lesson in {@code review}, or null when it says too little. */
  public static Lesson of(PositionReview review) {
    if (review == null || review.best().isEmpty() || review.humanShares().isEmpty()) {
      return null;
    }
    double best = review.best().get().scoreLead();
    double found = 0.0;
    double missed = 0.0;
    double lost = 0.0;
    Map<String, Double> leads = new HashMap<String, Double>();
    for (PositionReview.Candidate candidate : review.candidates()) {
      leads.put(PositionReview.normalize(candidate.move()), candidate.scoreLead());
    }
    for (Map.Entry<String, Double> share : review.humanShares().entrySet()) {
      if ("pass".equals(share.getKey())) {
        continue;
      }
      Double lead = leads.get(share.getKey());
      double loss = lead == null ? UNSEARCHED_LOSS : Math.max(0.0, best - lead);
      if (loss <= GOOD_POINTS) {
        found += share.getValue();
      } else {
        missed += share.getValue();
        lost += share.getValue() * Math.min(MAX_STAKE, loss);
      }
    }
    double all = found + missed;
    if (!(all > 0.0)) {
      return null;
    }
    return new Lesson(found / all, missed > 0.0 ? lost / missed : 0.0);
  }

  /**
   * How good a lesson it is, 0 to 1: best where a fifth to three fifths of the rank find the move
   * and missing it costs, nothing where everybody finds it or nobody does.
   */
  public double worth() {
    double chance =
        found < 0.2 ? found / 0.2 : found <= 0.6 ? 1.0 : Math.max(0.0, (0.9 - found) / 0.3);
    return chance * stake / (stake + 3.0);
  }

  /**
   * Whether the player had something to find here, which is when the coach mentions it: at least
   * half of the rank misses it and pays for it. In real Fox games that is about one kyu position in
   * six and one dan position in twenty-five; at 60% and two points it was 40% of a kyu game, and a
   * note on every other move says nothing.
   */
  public boolean isHardSpot() {
    return found <= 0.5 && stake >= 4.0;
  }
}
