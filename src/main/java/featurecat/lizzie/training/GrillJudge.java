package featurecat.lizzie.training;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Judges a Grill Me answer the way the game's problem list judged the blunder: by the win rate (and
 * score) the move gives away against the engine's best move in the same position.
 *
 * <p>When the engine's search of the puzzle position looked at the answer closely, its own values
 * for that move are used: they come from the same search as the best move, so they compare like
 * with like. Otherwise the position after the answer is searched, and its value, seen from the
 * player's side, is compared with the best move's, exactly as the problem list compares the
 * positions before and after a game move.
 */
public final class GrillJudge {
  /**
   * A move the search explored with at least this many visits, and at least {@link
   * #CANDIDATE_SHARE} of the best move's, has values reliable enough to judge it by.
   */
  static final int MIN_CANDIDATE_VISITS = 50;

  static final double CANDIDATE_SHARE = 0.10;

  /** What a search found in one position, from the side of the player to move. */
  public record Position(
      int visits, double winrate, double scoreLead, boolean hasScore, List<Candidate> candidates) {
    public Position {
      candidates = List.copyOf(candidates);
    }

    /** The engine's choice, or empty before the search has one. */
    public Optional<Candidate> best() {
      return candidates.isEmpty() ? Optional.empty() : Optional.of(candidates.get(0));
    }

    /** The win rate with the best move, in percent. */
    public double bestWinrate() {
      return best().map(Candidate::winrate).orElse(winrate);
    }

    double bestScore() {
      return best().map(Candidate::scoreLead).orElse(scoreLead);
    }

    Optional<Candidate> candidate(String move) {
      String name = normalize(move);
      return candidates.stream().filter(c -> normalize(c.move()).equals(name)).findFirst();
    }
  }

  /**
   * A move the search explored.
   *
   * @param winrate the win rate after it, in percent, for the player to move
   * @param scoreLead the score lead after it, for the player to move
   */
  public record Candidate(String move, int visits, double winrate, double scoreLead) {}

  private GrillJudge() {}

  /** Whether the search of the puzzle position is enough to judge {@code move}. */
  public static boolean judgedBySearchBefore(Position before, GrillPuzzle puzzle, String move) {
    return fromSearchBefore(before, puzzle, move).isPresent();
  }

  /**
   * The judgement from the search of the puzzle position alone, or empty when the position after
   * the answer must be searched.
   */
  public static Optional<GrillGrade> fromSearchBefore(
      Position before, GrillPuzzle puzzle, String move) {
    String name = normalize(move);
    if (name.equals(normalize(puzzle.gameMove()))) {
      return Optional.of(gameMoveGrade(before, puzzle, move));
    }
    Optional<Candidate> best = before.best();
    if (best.isEmpty()) {
      return Optional.empty();
    }
    if (normalize(best.get().move()).equals(name)) {
      return Optional.of(
          new GrillGrade(
              move,
              GrillVerdict.PERFECT,
              0,
              before.hasScore() ? 0 : Double.NaN,
              best.get().move(),
              true,
              false,
              best.get().visits(),
              byPoints(before, before.hasScore() ? 0 : Double.NaN)));
    }
    Optional<Candidate> candidate = before.candidate(move);
    int needed =
        Math.max(MIN_CANDIDATE_VISITS, (int) Math.ceil(best.get().visits() * CANDIDATE_SHARE));
    if (candidate.isEmpty() || candidate.get().visits() < needed) {
      return Optional.empty();
    }
    double winrateLoss = Math.max(0, best.get().winrate() - candidate.get().winrate());
    double scoreLoss =
        before.hasScore()
            ? Math.max(0, best.get().scoreLead() - candidate.get().scoreLead())
            : Double.NaN;
    return Optional.of(
        grade(move, winrateLoss, scoreLoss, puzzle, before, candidate.get().visits()));
  }

  /**
   * The judgement from the search of the position after the answer.
   *
   * @param after the search of the position after {@code move}, from the opponent's side
   */
  public static GrillGrade fromSearchAfter(
      Position before, GrillPuzzle puzzle, String move, Position after) {
    Optional<GrillGrade> direct = fromSearchBefore(before, puzzle, move);
    if (direct.isPresent()) {
      return direct.get();
    }
    double winrateLoss = Math.max(0, before.bestWinrate() - (100 - after.winrate()));
    double scoreLoss =
        before.hasScore() && after.hasScore()
            ? Math.max(0, before.bestScore() + after.scoreLead())
            : Double.NaN;
    return grade(move, winrateLoss, scoreLoss, puzzle, before, after.visits());
  }

  private static GrillGrade gameMoveGrade(Position before, GrillPuzzle puzzle, String move) {
    return new GrillGrade(
        move,
        GrillVerdict.MISS,
        puzzle.gameWinrateLoss(),
        puzzle.gameScoreLoss(),
        before.best().map(Candidate::move).orElse(null),
        false,
        true,
        before.visits(),
        byPoints(before, puzzle.gameScoreLoss()));
  }

  private static GrillGrade grade(
      String move,
      double winrateLoss,
      double scoreLoss,
      GrillPuzzle puzzle,
      Position before,
      int visits) {
    return new GrillGrade(
        move,
        GrillVerdict.of(
            winrateLoss, scoreLoss, puzzle.gameWinrateLoss(), before.bestWinrate(), false),
        winrateLoss,
        scoreLoss,
        before.best().map(Candidate::move).orElse(null),
        false,
        false,
        visits,
        byPoints(before, scoreLoss));
  }

  private static boolean byPoints(Position before, double scoreLoss) {
    return Double.isFinite(scoreLoss) && GrillVerdict.decided(before.bestWinrate());
  }

  static String normalize(String move) {
    String trimmed = move == null ? "" : move.trim();
    return "pass".equalsIgnoreCase(trimmed) ? "pass" : trimmed.toUpperCase(Locale.ROOT);
  }
}
