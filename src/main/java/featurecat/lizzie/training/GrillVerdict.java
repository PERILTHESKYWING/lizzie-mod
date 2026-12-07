package featurecat.lizzie.training;

/**
 * How Grill Me rates an answer: by the win rate it gives away against the engine's best move, with
 * the points it gives away as a second check when the engine reports a score.
 */
public enum GrillVerdict {
  /** The engine's own move, or as good as it. */
  PERFECT(100),
  GREAT(80),
  GOOD(60),
  /** Clearly better than the game's move, but still a mistake: worth another try. */
  BETTER(20),
  /** No real improvement on the game's move. */
  MISS(0);

  /** Win rate given away, in percentage points, up to which an answer earns each rating. */
  static final double PERFECT_LOSS = 1.0;

  static final double GREAT_LOSS = 3.0;
  static final double GOOD_LOSS = 6.0;

  /**
   * Points given away up to which an answer earns each rating, where the game is decided: there the
   * win rate hardly moves even for a big mistake, but the points still show it.
   */
  static final double PERFECT_POINTS = 1.0;

  static final double GREAT_POINTS = 2.5;
  static final double GOOD_POINTS = 5.0;

  /** Below this win rate, or above 100 minus it, the game counts as decided. */
  static final double DECIDED = 10.0;

  /** A good answer must beat the game's move by at least this much win rate. */
  static final double MIN_IMPROVEMENT = 2.0;

  /** {@link #BETTER} wins back at least this share of what the game's move lost. */
  static final double BETTER_SHARE = 0.4;

  private final int points;

  GrillVerdict(int points) {
    this.points = points;
  }

  /** Points a first try with this rating earns, before a hint halves them. */
  public int points() {
    return points;
  }

  /** Whether the answer solves the puzzle. */
  public boolean solved() {
    return this == PERFECT || this == GREAT || this == GOOD;
  }

  /**
   * @param winrateLoss win rate the answer gives away, in percentage points
   * @param scoreLoss points it gives away, NaN when unknown
   * @param gameLoss win rate the game's move gave away
   * @param bestWinrate the win rate with the engine's best move, in percent
   * @param playedBest whether the answer is the engine's first choice
   */
  /** Whether a position with this best win rate is decided, so points tell moves apart. */
  public static boolean decided(double bestWinrate) {
    return bestWinrate < DECIDED || bestWinrate > 100 - DECIDED;
  }

  static GrillVerdict of(
      double winrateLoss,
      double scoreLoss,
      double gameLoss,
      double bestWinrate,
      boolean playedBest) {
    if (playedBest) {
      return PERFECT;
    }
    // Rated by the rounded number the panel shows, so "1.0%" is never called less than perfect.
    double loss = Math.round(Math.max(0, winrateLoss) * 10.0) / 10.0;
    GrillVerdict byWinrate =
        loss <= PERFECT_LOSS
            ? PERFECT
            : loss <= GREAT_LOSS ? GREAT : loss <= GOOD_LOSS ? GOOD : BETTER;
    GrillVerdict rating = byWinrate;
    if (decided(bestWinrate) && Double.isFinite(scoreLoss)) {
      double points = Math.round(Math.max(0, scoreLoss) * 10.0) / 10.0;
      GrillVerdict byPoints =
          points <= PERFECT_POINTS
              ? PERFECT
              : points <= GREAT_POINTS ? GREAT : points <= GOOD_POINTS ? GOOD : BETTER;
      if (byPoints.compareTo(rating) > 0) {
        rating = byPoints;
      }
    }
    if (rating.solved() && (rating == PERFECT || loss <= gameLoss - MIN_IMPROVEMENT)) {
      return rating;
    }
    return loss <= gameLoss * (1 - BETTER_SHARE) ? BETTER : MISS;
  }
}
