package featurecat.lizzie.ghost;

import featurecat.lizzie.training.PlayStrength;
import featurecat.lizzie.training.Reading;
import java.util.List;
import java.util.function.Predicate;

/**
 * How far a ghost has to read so that it loses as many points a move as its player, from the
 * positions of {@link GhostTrial} so far.
 */
public final class GhostMatch {
  /** With fewer moves than this the ghost keeps the strength of its rank. */
  public static final int ENOUGH = 100;

  /**
   * What is left of the points a player loses a move when they get one rank stronger: 2,542 players
   * of Fox games lost 2.7 a move at 1 dan and 1.0 at 9 dan ({@code data/strength_calibration}).
   */
  private static final double NEXT_RANK = 0.89;

  /** Fewer points a move than this make no difference to anyone. */
  private static final double NOTICED = 0.05;

  /** From here on more moves change little. */
  public static final int PLENTY = 1000;

  /** The parts of a game, by the number of the move. */
  public enum Part {
    OPENING,
    MIDDLE,
    ENDGAME;

    private static Part of(GhostSample sample) {
      return sample.move() <= Reading.OPENING_ENDS
          ? OPENING
          : sample.move() <= Reading.MIDDLE_ENDS ? MIDDLE : ENDGAME;
    }

    private boolean has(GhostSample sample) {
      return of(sample) == this;
    }
  }

  /** The lambdas a ghost is tried at; what lies between them is worked out. */
  static final double[] LAMBDAS = {
    20, 8, 4, 2.8, 2, 1.4, 1, 0.7, 0.5, 0.35, 0.25, 0.15, 0.08, 0.04, 0.01
  };

  private final List<GhostSample> samples;
  private final double player;
  private final Reading reading;

  GhostMatch(List<GhostSample> samples) {
    this.samples = List.copyOf(samples);
    this.player = player(sample -> true);
    this.reading = reading(0);
  }

  /** How many of the player's moves were looked at. */
  public int moves() {
    return samples.size();
  }

  public boolean isKnown() {
    return samples.size() >= ENOUGH;
  }

  /** The points the player loses a move while a game is open. */
  public double player() {
    return player;
  }

  /** The points a ghost that reads so far loses a move in the same positions. */
  public double ghost(Reading reading) {
    return ghost(sample -> true, reading);
  }

  /** How far the ghost reads to lose as much as its player, or as near to that as there is. */
  public Reading reading() {
    return reading;
  }

  /**
   * The same for a ghost that is {@code ranks} stronger than its player: the same moves with fewer
   * mistakes. A part of the game of which enough moves are known has a lambda of its own; the
   * others share one.
   */
  public Reading reading(int ranks) {
    if (!isKnown()) return Reading.even(PlayStrength.OWN * Math.pow(0.5, ranks));
    double left = Math.pow(NEXT_RANK, ranks);
    Predicate<GhostSample> rest = sample -> !isKnown(Part.of(sample));
    double shared = losing(count(rest) >= ENOUGH ? rest : sample -> true, left);
    double[] lambdas = new double[Part.values().length];
    for (Part part : Part.values()) {
      lambdas[part.ordinal()] = isKnown(part) ? losing(part::has, left) : shared;
    }
    return new Reading(lambdas[0], lambdas[1], lambdas[2]);
  }

  private boolean isKnown(Part part) {
    return moves(part) >= ENOUGH;
  }

  /** How many moves of {@code part} were looked at. */
  public int moves(Part part) {
    return (int) count(part::has);
  }

  private long count(Predicate<GhostSample> which) {
    return samples.stream().filter(which).count();
  }

  /** The points the player loses a move in {@code part}; NaN when none was looked at. */
  public double player(Part part) {
    return player(part::has);
  }

  public double ghost(Part part, Reading reading) {
    return ghost(part::has, reading);
  }

  private double ghost(Predicate<GhostSample> which, Reading reading) {
    return samples.stream()
        .filter(which)
        .mapToDouble(sample -> at(sample.ghost(), reading.at(sample.move())))
        .average()
        .orElse(Double.NaN);
  }

  /**
   * The player loses more than anyone who plays the moves of the ghost's rank blindly. It is asked
   * after every move, so chance must not decide it.
   */
  boolean isTooStrong() {
    Reading blind = Reading.even(Reading.MOST);
    return isKnown() && player > ghost(blind) + Math.max(NOTICED, 2 * doubt(blind));
  }

  /** The points a move by which the two may still differ, as one standard error. */
  public double doubt() {
    return doubt(reading);
  }

  private double doubt(Reading reading) {
    if (samples.size() < 2) return Double.POSITIVE_INFINITY;
    double mean = player - ghost(reading);
    double sum = 0;
    for (GhostSample each : samples) {
      double off = each.player() - at(each.ghost(), reading.at(each.move())) - mean;
      sum += off * off;
    }
    return Math.sqrt(sum / (samples.size() - 1) / samples.size());
  }

  private static int nearest(double lambda) {
    int nearest = 0;
    for (int i = 1; i < LAMBDAS.length; i++) {
      if (distance(LAMBDAS[i], lambda) < distance(LAMBDAS[nearest], lambda)) nearest = i;
    }
    return nearest;
  }

  private static double distance(double one, double other) {
    return Math.abs(Math.log(one / other));
  }

  /** The share of the player's moves that are the ghost's first choice, from 0 to 1. */
  public double guessed() {
    return share(sample -> sample.guessed()[nearest(reading.at(sample.move()))]);
  }

  /** The same for anyone of the rank. */
  public double usual() {
    return share(GhostSample::usual);
  }

  private double share(Predicate<GhostSample> which) {
    if (samples.isEmpty()) return 0;
    return (double) samples.stream().filter(which).count() / samples.size();
  }

  private double player(Predicate<GhostSample> which) {
    return samples.stream()
        .filter(which)
        .mapToDouble(GhostSample::player)
        .average()
        .orElse(Double.NaN);
  }

  /** What the ghost loses a move at each lambda. */
  private double[] ghost(Predicate<GhostSample> which) {
    double[] sum = new double[LAMBDAS.length];
    int count = 0;
    for (GhostSample each : samples) {
      if (!which.test(each)) continue;
      count++;
      for (int i = 0; i < sum.length; i++) sum[i] += each.ghost()[i];
    }
    for (int i = 0; i < sum.length; i++) sum[i] = count == 0 ? Double.NaN : sum[i] / count;
    return sum;
  }

  /** Between two lambdas the loss changes evenly with each halving. */
  private static double at(double[] losses, double lambda) {
    for (int i = 0; i + 1 < LAMBDAS.length; i++) {
      if (lambda < LAMBDAS[i + 1]) continue;
      double share =
          Math.log(LAMBDAS[i] / Math.min(lambda, LAMBDAS[i]))
              / Math.log(LAMBDAS[i] / LAMBDAS[i + 1]);
      return losses[i] + share * (losses[i + 1] - losses[i]);
    }
    return losses[losses.length - 1];
  }

  /**
   * The lambda at which the ghost loses {@code share} of what the player loses in these positions,
   * or the nearest one there is. Reading further costs fewer points, so the losses fall from one
   * lambda to the next.
   */
  private double losing(Predicate<GhostSample> which, double share) {
    double points = share * player(which);
    double[] ghost = ghost(which);
    int last = LAMBDAS.length - 1;
    if (points >= ghost[0]) return LAMBDAS[0];
    for (int i = 0; i < last; i++) {
      if (points > ghost[i] || points < ghost[i + 1]) continue;
      double between =
          ghost[i] == ghost[i + 1] ? 0 : (ghost[i] - points) / (ghost[i] - ghost[i + 1]);
      return LAMBDAS[i] * Math.pow(LAMBDAS[i + 1] / LAMBDAS[i], between);
    }
    return LAMBDAS[last];
  }
}
