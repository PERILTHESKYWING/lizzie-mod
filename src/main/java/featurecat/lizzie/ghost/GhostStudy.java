package featurecat.lizzie.ghost;

import featurecat.lizzie.study.GameMoves;
import featurecat.lizzie.study.GameStudy;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyMove;
import java.util.concurrent.CompletableFuture;

/** Holds a player's moves against what a ghost would have played, and what the difference cost. */
public final class GhostStudy {
  /** A move is better or worse than the ghost's from this many points on. */
  static final double POINTS = 2.0;

  /** Points say little once a game is this far decided. */
  private static final double DECIDED = 0.97;

  public enum Kind {
    /** The ghost's move, and a good enough one. */
    SAME,
    /** The ghost's move, and a mistake: the player makes it as they always do. */
    HABIT,
    /** Another move, worth more than the ghost's. */
    BETTER,
    /** Another move, worth less than the ghost's. */
    WORSE,
    /** Another move, worth as much, or nothing is known. */
    OTHER
  }

  /**
   * One move of the game.
   *
   * @param guess what the ghost expected, or null when it had no idea
   * @param points what the move won over the ghost's, or for a habit over the best one
   */
  public record Compared(StudyMove move, Kind kind, Ghost.Guess guess, double points) {}

  private final GameStudy study;
  private final HumanLens lens;

  public GhostStudy(StudyEngine engine, HumanLens lens) {
    this.study = new GameStudy(engine, lens);
    this.lens = lens;
  }

  public CompletableFuture<Compared> compare(Ghost ghost, StudyMove move, StudyEngine.Job job) {
    return lens.view(move.before(), ghost.rank().profile(), job)
        .thenCompose(
            view -> {
              Ghost.Guess guess =
                  view.hasOpinion()
                      ? ghost.guess(move.before().position(), move.black(), view, move.played())
                      : null;
              if (guess == null) return done(move, Kind.OTHER, null, 0);
              if (guess.right(move.played())) {
                return GameMoves.isMistake(move)
                    ? done(move, Kind.HABIT, guess, -move.pointsLost())
                    : done(move, Kind.SAME, guess, 0);
              }
              if (move.winrate() > DECIDED || move.winrate() < 1 - DECIDED) {
                return done(move, Kind.OTHER, guess, 0);
              }
              return study
                  .loss(move, guess.favourite(), job)
                  .thenApply(
                      loss -> {
                        double won = loss - move.pointsLost();
                        Kind kind =
                            won >= POINTS ? Kind.BETTER : won <= -POINTS ? Kind.WORSE : Kind.OTHER;
                        return new Compared(move, kind, guess, won);
                      });
            });
  }

  private static CompletableFuture<Compared> done(
      StudyMove move, Kind kind, Ghost.Guess guess, double points) {
    return CompletableFuture.completedFuture(new Compared(move, kind, guess, points));
  }
}
