package featurecat.lizzie.study;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Compares a player's moves with what players of their rank, and of the next one, would have
 * played: how hard each missed move was, which moves were better than their rank finds, and where a
 * player one rank up would have gained points.
 */
public final class GameStudy {
  /** The ranks asked when looking for the weakest one that finds a move. */
  static final List<StudyRank> FINDERS =
      List.of(
          StudyRank.kyu(15),
          StudyRank.kyu(10),
          StudyRank.kyu(5),
          StudyRank.kyu(1),
          StudyRank.dan(3),
          StudyRank.dan(6),
          StudyRank.dan(9));

  /** A move the next rank plays counts from this gain on, in points. */
  static final double GAIN = 2.0;

  /** ... when players of that rank play it at least this often. */
  static final double TYPICAL = 0.2;

  static final int NEXT_RANK_MOVES = 5;

  /** A find: a move this rank plays this rarely ... */
  static final double RARE_FIND = 0.05;

  /** ... that gives away next to nothing ... */
  static final double FIND_LOSS = 0.5;

  /** ... where the rank's usual move gives away at least this much. */
  static final double FIND_GAIN = 2.0;

  private static final int CHECK_VISITS = 40;

  /**
   * How hard a missed move was.
   *
   * @param found how often the player's rank finds a move as good as the best, from 0 to 1
   */
  public record Label(StudyMove move, Difficulty difficulty, double found) {}

  /**
   * A move where the next rank would have done better.
   *
   * @param better the move that rank plays most
   * @param gain the points it saves
   */
  public record Step(StudyMove move, String better, double gain, double share) {}

  /**
   * A move better than the player's rank finds.
   *
   * @param usual the move the rank would have played
   * @param gain the points that move would have cost
   */
  public record Find(StudyMove move, String usual, double gain) {}

  private final StudyEngine engine;
  private final HumanLens lens;

  public GameStudy(StudyEngine engine, HumanLens lens) {
    this.engine = engine;
    this.lens = lens;
  }

  /** How hard the move {@code move} missed was for {@code rank}. */
  public CompletableFuture<Label> label(StudyMove move, StudyRank rank, StudyEngine.Job job) {
    return lens.view(move.before(), rank.profile(), job)
        .thenApply(view -> new Label(move, Difficulty.of(move, view), move.foundBy(view)));
  }

  /** The weakest rank that usually finds the move; null when even 9 dan players seldom do. */
  public CompletableFuture<StudyRank> finder(StudyMove move, StudyEngine.Job job) {
    return finder(move, 0, job);
  }

  private CompletableFuture<StudyRank> finder(StudyMove move, int from, StudyEngine.Job job) {
    if (from >= FINDERS.size()) return CompletableFuture.completedFuture(null);
    StudyRank rank = FINDERS.get(from);
    return lens.view(move.before(), rank.profile(), job)
        .thenCompose(
            view ->
                view.hasOpinion() && move.foundBy(view) >= Difficulty.KNOWN
                    ? CompletableFuture.completedFuture(rank)
                    : finder(move, from + 1, job));
  }

  /** The rank's own surprise: a move it almost never plays that beats its usual one. */
  public CompletableFuture<Find> find(StudyMove move, StudyRank rank, StudyEngine.Job job) {
    if (move.pointsLost() > FIND_LOSS) return CompletableFuture.completedFuture(null);
    return lens.view(move.before(), rank.profile(), job)
        .thenCompose(
            view -> {
              String usual = view.favourite();
              if (!view.hasOpinion()
                  || "pass".equals(usual)
                  || view.share(move.played()) > RARE_FIND
                  || view.share(usual) < TYPICAL) {
                return CompletableFuture.completedFuture((Find) null);
              }
              return loss(move, usual, job)
                  .thenApply(
                      loss -> {
                        double gain = loss - move.pointsLost();
                        return gain >= FIND_GAIN ? new Find(move, usual, gain) : null;
                      });
            });
  }

  /** What a player of {@code next} would have gained with this move, or null for nothing much. */
  public CompletableFuture<Step> step(StudyMove move, StudyRank next, StudyEngine.Job job) {
    if (move.pointsLost() < GAIN) return CompletableFuture.completedFuture(null);
    return lens.view(move.before(), next.profile(), job)
        .thenCompose(
            view -> {
              String better = view.favourite();
              if (!view.hasOpinion()
                  || "pass".equals(better)
                  || better.equalsIgnoreCase(move.played())
                  || view.share(better) < TYPICAL) {
                return CompletableFuture.completedFuture((Step) null);
              }
              return loss(move, better, job)
                  .thenApply(
                      loss -> {
                        double gain = move.pointsLost() - loss;
                        return gain >= GAIN
                            ? new Step(move, better, gain, view.share(better))
                            : null;
                      });
            });
  }

  /** The moves that separate the player from {@code next}, the most telling first. */
  public CompletableFuture<List<Step>> steps(
      List<StudyMove> moves, StudyRank next, StudyEngine.Job job) {
    return each(moves, move -> step(move, next, job), step -> {})
        .thenApply(
            steps ->
                steps.stream()
                    .sorted(Comparator.comparingDouble(s -> -s.gain() * s.share()))
                    .limit(NEXT_RANK_MOVES)
                    .toList());
  }

  /** The points {@code move} gives away, from the game's analysis or a search of that move. */
  private CompletableFuture<Double> loss(StudyMove position, String move, StudyEngine.Job job) {
    OptionalDouble known = position.lossOf(move);
    if (known.isPresent()) return CompletableFuture.completedFuture(known.getAsDouble());
    return engine
        .ask(position.before().visits(CHECK_VISITS).only(move), job)
        .thenApply(answer -> Math.max(0, position.lead() - answer.lead()));
  }

  /** Asks about every item; {@code seen} hears each result that is not null as it comes. */
  static <T, R> CompletableFuture<List<R>> each(
      List<T> items, java.util.function.Function<T, CompletableFuture<R>> ask, Consumer<R> seen) {
    List<CompletableFuture<R>> asked = new ArrayList<>();
    for (T item : items) {
      asked.add(
          ask.apply(item)
              .thenApply(
                  result -> {
                    if (result != null) seen.accept(result);
                    return result;
                  }));
    }
    return all(asked);
  }

  /** Every answer that is not null, once all are there. */
  static <T> CompletableFuture<List<T>> all(List<CompletableFuture<T>> asked) {
    return CompletableFuture.allOf(asked.toArray(CompletableFuture[]::new))
        .thenApply(
            all -> asked.stream().map(CompletableFuture::join).filter(r -> r != null).toList());
  }

  /** Whether {@code failure} only says that the questions were dropped. */
  public static boolean isCancelled(Throwable failure) {
    for (Throwable t = failure; t != null; t = t.getCause()) {
      if (t instanceof CancellationException) return true;
    }
    return false;
  }
}
