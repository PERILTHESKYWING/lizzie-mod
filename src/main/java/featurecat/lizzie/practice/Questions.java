package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.Tenuki;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * Finds the questions of the judgement drills: takes a game from the shelf, asks KataGo about one
 * of its positions, and tries the next game while there is nothing clear to ask.
 */
public final class Questions {
  private static final int VISITS = 100;
  private static final int TRIES = 14;

  /** Points between answering and playing elsewhere for the answer to be clear. */
  private static final double CLEAR = 3;

  private final GameShelf games;
  private final StudyEngine engine;
  private final Random random;

  /** Clear questions of the kind not wanted when they were found. */
  private final Map<Tenuki.Answer, SenteQuestion> spare = new ConcurrentHashMap<>();

  private final AtomicBoolean askedSente = new AtomicBoolean();

  public Questions(GameShelf games, StudyEngine engine, Random random) {
    this.games = games;
    this.engine = engine;
    this.random = random;
  }

  /**
   * The position after {@code moves} of the game's moves, as a question for KataGo. The last one
   * goes along as a move, or KataGo would not know that a ko was just taken and take it back.
   */
  public static StudyQuery query(PlayedGame game, int moves) {
    String rules = rules(game.info());
    double komi = game.komi(6.5);
    GoPosition now = game.after(moves);
    if (moves > 0) {
      GoPosition before = game.after(moves - 1);
      int last = game.moves()[moves - 1];
      // Someone who plays twice in a row is no line of moves for KataGo.
      if (before.isLegal(last) && before.isBlackToMove() != now.isBlackToMove()) {
        return StudyQuery.of(before, rules, komi)
            .play(StudyQuery.name(last, now.width(), now.height()));
      }
    }
    return StudyQuery.of(now, rules, komi);
  }

  private static String rules(GameMetadata info) {
    return info.rules().toLowerCase(Locale.ROOT).startsWith("j") ? "japanese" : "chinese";
  }

  /** The end of a game that was played out. */
  public CompletableFuture<Optional<Counting>> counting(StudyEngine.Job job) {
    return search(
        Questions::wasCounted,
        200,
        TRIES,
        job,
        game -> {
          double komi = game.komi(6.5);
          GoPosition end = game.after(game.length());
          return engine
              .ask(StudyQuery.of(end, "chinese", komi).visits(VISITS).ownership(), job)
              .thenApply(answer -> Counting.of(game, komi, answer));
        });
  }

  private static boolean wasCounted(GameMetadata info) {
    return info.result().matches("[BW]\\+[0-9.]+") && info.handicap() == 0;
  }

  public CompletableFuture<Optional<WeakGroup>> weakGroup(StudyEngine.Job job) {
    return search(
        info -> true,
        90,
        TRIES,
        job,
        game -> {
          int moves = 50 + random.nextInt(Math.min(game.length(), 160) - 50);
          return engine
              .ask(query(game, moves).visits(VISITS).ownership(), job)
              .thenApply(answer -> WeakGroup.of(game, moves, answer));
        });
  }

  /** A move after which it is clear whether it has to be answered; both answers come up alike. */
  public CompletableFuture<Optional<SenteQuestion>> sente(StudyEngine.Job job) {
    Tenuki tenuki = new Tenuki(engine, VISITS);
    // The first question may be either; a good one of the kind not wanted is kept for later.
    Tenuki.Answer wanted = random.nextBoolean() ? Tenuki.Answer.YES : Tenuki.Answer.NO;
    SenteQuestion kept = spare(wanted);
    if (kept != null) return CompletableFuture.completedFuture(Optional.of(kept));
    boolean first = !askedSente.getAndSet(true);
    return search(
        info -> true,
        120,
        TRIES,
        job,
        game -> {
          int moves = 60 + random.nextInt(Math.min(game.length(), 230) - 60);
          if (game.moves()[moves - 1] < 0) {
            return CompletableFuture.completedFuture(Optional.empty());
          }
          SenteQuestion open = new SenteQuestion(game, moves, null);
          return tenuki
              .judge(query(game, moves), open.lastName(), job)
              .thenApply(
                  verdict ->
                      verdict == null
                          ? Optional.empty()
                          : keep(new SenteQuestion(game, moves, verdict), first ? null : wanted));
        });
  }

  /** The question if it is clear and of the kind wanted (null: either); others are for later. */
  Optional<SenteQuestion> keep(SenteQuestion made, Tenuki.Answer wanted) {
    Tenuki.Answer answer = made.verdict().answer();
    if (answer == Tenuki.Answer.EITHER || Math.abs(made.verdict().cost()) < CLEAR) {
      return Optional.empty();
    }
    if (wanted == null || answer == wanted) return Optional.of(made);
    spare.put(answer, made);
    return Optional.empty();
  }

  /** A question of this kind found earlier, or null. */
  SenteQuestion spare(Tenuki.Answer wanted) {
    return spare.remove(wanted);
  }

  private <T> CompletableFuture<Optional<T>> search(
      java.util.function.Predicate<GameMetadata> wanted,
      int shortest,
      int tries,
      StudyEngine.Job job,
      Function<PlayedGame, CompletableFuture<Optional<T>>> look) {
    return games
        .next(wanted, shortest)
        .thenComposeAsync(look, games.thread())
        .thenCompose(
            found ->
                found.isPresent() || tries <= 1 || job.isCancelled()
                    ? CompletableFuture.completedFuture(found)
                    : search(wanted, shortest, tries - 1, job, look));
  }
}
