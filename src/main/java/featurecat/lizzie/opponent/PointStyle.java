package featurecat.lizzie.opponent;

import java.util.List;

/** A style that only looks at where a move goes, without asking the engine anything. */
abstract class PointStyle implements OpponentStyle {
  /** How far the score's openness usually differs between the moves of one position. */
  private static final double USUAL_SPREAD = 0.4;

  private final String id;

  PointStyle(String id) {
    this.id = id;
  }

  @Override
  public final String id() {
    return id;
  }

  @Override
  public final double[] appeal(Turn turn) {
    List<MoveOption> options = turn.options();
    double strength = strength(turn.board().progress());
    double usualStdev = usualStdev(options);
    double[] appeal = new double[options.size()];
    for (int i = 0; i < appeal.length; i++) {
      MoveOption option = options.get(i);
      int[] point = turn.board().point(option.move());
      double liking = point == null ? 0.0 : liking(turn.board(), point);
      double openness =
          Double.isFinite(option.scoreStdev()) && Double.isFinite(usualStdev)
              ? Math.max(-1.0, Math.min(1.0, (option.scoreStdev() - usualStdev) / USUAL_SPREAD))
              : 0.0;
      appeal[i] = Math.exp(strength * (liking + openness * likesOpenGames()));
    }
    return appeal;
  }

  /** How much of the style is left at this point of the game, 1 to 0, on the scale of 19x19. */
  abstract double strength(double progress);

  /** The liking for a point as an exponent: 0 is neutral, 0.7 about twice as likely. */
  abstract double liking(OpponentBoard board, int[] point);

  /** Above 0 the style seeks moves that keep the score open, below 0 moves that settle it. */
  double likesOpenGames() {
    return 0.0;
  }

  /** 1 up to {@code from}, falling to 0 at {@code to}. */
  static double fading(double progress, double from, double to) {
    return Math.max(0.0, Math.min(1.0, (to - progress) / (to - from)));
  }

  /** The openness of the moves people play here, each counted by its share. */
  private static double usualStdev(List<MoveOption> options) {
    double sum = 0.0;
    double shares = 0.0;
    for (MoveOption option : options) {
      if (Double.isFinite(option.scoreStdev()) && option.visits() > 0) {
        sum += option.share() * option.scoreStdev();
        shares += option.share();
      }
    }
    return shares > 0.0 ? sum / shares : Double.NaN;
  }
}
