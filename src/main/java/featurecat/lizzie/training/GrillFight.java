package featurecat.lizzie.training;

import java.util.List;
import java.util.Optional;

/**
 * When a Grill Me puzzle is a fight that has to be played out, not just started well. After a good
 * answer the engine's reply is played; if that reply is close to the answer and the position after
 * it has one clearly best move nearby (every other move loses much more), the player has to find
 * that move too, and so on for a few moves. Calm positions, where the reply goes elsewhere or many
 * moves are about as good, end after the first answer as before.
 *
 * <p>Everything comes from the analysis the engine already does (its best moves, their values and
 * their lines); there is no model of its own.
 */
public final class GrillFight {
  /** The player answers at most this many moves of one fight, the first answer included. */
  public static final int MAX_MOVES = 4;

  /** Moves this close to each other (in lines, either way) count as one local fight. */
  static final int LOCAL = 3;

  /** A move is forcing when the next best loses at least this much win rate, in points. */
  static final double FORCING_GAP = 7.0;

  /** ...or, where the game is decided, at least this many points. */
  static final double FORCING_POINTS = 3.0;

  private GrillFight() {}

  /** Whether two board points are within {@link #LOCAL} lines of each other. */
  public static boolean local(int[] a, int[] b) {
    return a != null
        && b != null
        && a.length >= 2
        && b.length >= 2
        && a[0] >= 0
        && b[0] >= 0
        && Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1])) <= LOCAL;
  }

  /**
   * The engine's reply to the answer, as "Q16", or empty when it is unknown or a pass.
   *
   * @param afterAnswer the search of the position after the answer, from the opponent's side; used
   *     when it has looked far enough
   * @param answerLine the engine's line starting with the answer, from the search before it, or an
   *     empty list
   */
  public static Optional<String> reply(Position afterAnswer, List<String> answerLine) {
    if (afterAnswer != null && afterAnswer.visits() >= GrillCheck.MIN_VISITS) {
      Optional<String> best = afterAnswer.best().map(Candidate::move);
      if (best.isPresent()) {
        return playable(best.get());
      }
    }
    if (answerLine != null && answerLine.size() >= 2) {
      return playable(answerLine.get(1));
    }
    return Optional.empty();
  }

  private static Optional<String> playable(String move) {
    String name = GrillJudge.normalize(move);
    return name.isEmpty() || name.equals("pass") ? Optional.empty() : Optional.of(name);
  }

  /**
   * The next move the player has to find after the engine's reply, as a puzzle of its own, or empty
   * when the fight is over: the best move is not near the fight or other moves are nearly as good.
   *
   * @param atReply the search of the position after the reply, from the player's side
   * @param bestPoint the board point of the engine's best move there
   * @param reply the reply's point
   * @param answer the point of the player's last answer
   * @param moveNumber the number of the move the player now plays
   * @param black whether the player has Black
   */
  public static Optional<GrillPuzzle> nextMove(
      Position atReply, int[] bestPoint, int[] reply, int[] answer, int moveNumber, boolean black) {
    List<Candidate> candidates = atReply.candidates();
    if (candidates.size() < 2 || !(local(bestPoint, reply) || local(bestPoint, answer))) {
      return Optional.empty();
    }
    Candidate best = candidates.get(0);
    Candidate second = candidates.get(1);
    double gap = Math.max(0, best.winrate() - second.winrate());
    double pointsGap =
        atReply.hasScore() ? Math.max(0, best.scoreLead() - second.scoreLead()) : Double.NaN;
    boolean byPoints = GrillVerdict.decided(best.winrate()) && Double.isFinite(pointsGap);
    boolean forcing = byPoints ? pointsGap >= FORCING_POINTS : gap >= FORCING_GAP;
    if (!forcing) {
      return Optional.empty();
    }
    // The runner-up plays the part of the game's move: a good answer must clearly beat it. Where
    // points decide, the win rate hardly moves, so it must not hold a good answer back.
    double winrateLoss =
        byPoints ? Math.max(gap, GrillVerdict.GOOD_LOSS + GrillVerdict.MIN_IMPROVEMENT) : gap;
    return Optional.of(new GrillPuzzle(moveNumber, black, "", winrateLoss, pointsGap));
  }

  /** The verdict of a fight: its worst move. */
  public static GrillVerdict worst(GrillVerdict a, GrillVerdict b) {
    return a == null ? b : b == null ? a : a.compareTo(b) >= 0 ? a : b;
  }

  /** Shortcuts so callers can read the judge's records as fight inputs. */
  public record Position(
      int visits, double winrate, double scoreLead, boolean hasScore, List<Candidate> candidates) {
    public Position {
      candidates = List.copyOf(candidates);
    }

    public static Position of(GrillJudge.Position position) {
      return new Position(
          position.visits(),
          position.winrate(),
          position.scoreLead(),
          position.hasScore(),
          position.candidates().stream()
              .map(c -> new Candidate(c.move(), c.visits(), c.winrate(), c.scoreLead()))
              .toList());
    }

    Optional<Candidate> best() {
      return candidates.isEmpty() ? Optional.empty() : Optional.of(candidates.get(0));
    }
  }

  public record Candidate(String move, int visits, double winrate, double scoreLead) {}
}
