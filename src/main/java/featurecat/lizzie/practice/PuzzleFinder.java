package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.HumanView;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

/**
 * Finds puzzles in real games: positions where one move is far better than all others. A glance at
 * every position of a game shows where the players went wrong; there, and right after, the best
 * move is worth most. A short look picks the candidates, a long one makes sure, and KataGo's human
 * network says which ranks find the move. Moves everybody plays and moves nobody finds are left
 * out.
 */
public final class PuzzleFinder {
  private static final int LOOK = 40;
  private static final int SURE = 400;

  /** So many of a game's biggest mistakes are looked at, before and after they were played. */
  private static final int MISTAKES = 6;

  /** The glance takes a smaller one for its own noise. */
  private static final double NOTICED = 1.5;

  private static final int EARLIEST = 12;
  private static final int LATEST = 220;

  /** The right move is worth this many points more than any other. */
  static final double GAP = 3;

  /** ... and this much of the win, unless the game is close to even in points anyway. */
  static final double WINRATE_GAP = 0.04;

  /** Fewer points do when so much of the win hangs on them. */
  static final double CLOSE_GAP = 2;

  static final double CLOSE_WINRATE_GAP = 0.1;

  /** A move this close to the best one is right too. */
  static final double AS_GOOD = 1;

  /** The ranks the human network is asked about; those between follow from their neighbours. */
  static final List<StudyRank> RANKS =
      List.of(
          StudyRank.kyu(15),
          StudyRank.kyu(8),
          StudyRank.kyu(3),
          StudyRank.dan(1),
          StudyRank.dan(3),
          StudyRank.dan(5),
          StudyRank.dan(7),
          StudyRank.dan(9));

  /** Even 9 dans have to find it this often, or it is a move for machines. */
  static final double FAIR = 0.2;

  /** Beginners must not find it more often than this: no thought is needed for those. */
  static final double EASY = 0.6;

  private final GameShelf games;
  private final StudyEngine engine;
  private final HumanLens lens;

  public PuzzleFinder(GameShelf games, StudyEngine engine, HumanLens lens) {
    this.games = games;
    this.engine = engine;
    this.lens = lens;
  }

  /** Looks at one game; most have a puzzle or two, some none. */
  public CompletableFuture<List<Puzzle>> search(StudyEngine.Job job) {
    return games
        .next(info -> true, 2 * EARLIEST)
        .thenComposeAsync(game -> search(game, job), games.thread());
  }

  CompletableFuture<List<Puzzle>> search(PlayedGame game, StudyEngine.Job job) {
    int last = Math.min(game.length(), LATEST);
    List<CompletableFuture<StudyAnswer>> glances = new ArrayList<>();
    for (int moves = EARLIEST; moves <= last; moves++) {
      glances.add(engine.ask(open(game, moves).query().visits(1), job));
    }
    return CompletableFuture.allOf(glances.toArray(new CompletableFuture<?>[0]))
        .thenCompose(
            all -> {
              double[] leads = glances.stream().mapToDouble(g -> g.join().lead()).toArray();
              return look(game, places(game, EARLIEST, leads), job);
            });
  }

  private CompletableFuture<List<Puzzle>> look(
      PlayedGame game, Set<Integer> places, StudyEngine.Job job) {
    List<CompletableFuture<Optional<Puzzle>>> found = new ArrayList<>();
    for (int moves : places) {
      Puzzle open = open(game, moves);
      found.add(
          ask(engine, open, LOOK, job)
              .thenCompose(
                  look ->
                      choose(open, look, 1).isEmpty()
                          ? CompletableFuture.completedFuture(Optional.empty())
                          : confirm(open, job)));
    }
    return CompletableFuture.allOf(found.toArray(new CompletableFuture<?>[0]))
        .thenApply(all -> found.stream().flatMap(f -> f.join().stream()).toList());
  }

  /**
   * The positions around the biggest mistakes: the one a mistake was played in, and the one after
   * it, where the other side can punish it. None where a ko was just taken.
   *
   * @param leads the lead of the side to move after {@code first} moves, and after each one more
   */
  static Set<Integer> places(PlayedGame game, int first, double[] leads) {
    List<Integer> mistakes = new ArrayList<>();
    for (int i = 0; i + 1 < leads.length; i++) {
      if (leads[i] + leads[i + 1] >= NOTICED) mistakes.add(i);
    }
    mistakes.sort(Comparator.comparingDouble(i -> -(leads[i] + leads[i + 1])));
    Set<Integer> places = new TreeSet<>();
    for (int i : mistakes.subList(0, Math.min(MISTAKES, mistakes.size()))) {
      for (int moves = first + i; moves <= first + i + 1; moves++) {
        if (game.moves()[moves - 1] >= 0 && game.after(moves).koPoint() < 0) places.add(moves);
      }
    }
    return places;
  }

  /** The position as a puzzle that still lacks its answer. */
  static Puzzle open(PlayedGame game, int moves) {
    PlayedGame part =
        new PlayedGame(
            game.id(),
            game.info(),
            game.start(),
            java.util.Arrays.copyOf(game.moves(), moves),
            java.util.Arrays.copyOf(game.black(), moves));
    boolean japanese = game.info().rules().toLowerCase(java.util.Locale.ROOT).startsWith("j");
    return new Puzzle(part, List.of(), List.of(), 0, 0, Puzzle.Phase.of(moves), japanese);
  }

  /**
   * A search of the position. Where one move is so much better that nothing else was tried, the
   * others are searched without it: how far they are behind is what makes the puzzle.
   */
  static CompletableFuture<StudyAnswer> ask(
      StudyEngine engine, Puzzle open, int visits, StudyEngine.Job job) {
    return engine
        .ask(open.query().visits(visits), job)
        .thenCompose(
            answer -> {
              boolean compared = answer.moves().stream().skip(1).anyMatch(m -> m.visits() > 1);
              if (compared || answer.moves().isEmpty()) {
                return CompletableFuture.completedFuture(answer);
              }
              String best = answer.moves().get(0).move();
              return engine
                  .ask(open.query().without(best).visits(Math.max(10, visits / 4)), job)
                  .thenApply(answer::and);
            });
  }

  private CompletableFuture<Optional<Puzzle>> confirm(Puzzle open, StudyEngine.Job job) {
    return ask(engine, open, SURE, job)
        .thenCompose(
            sure -> {
              Optional<Puzzle> chosen = choose(open, sure, 8);
              if (chosen.isEmpty()) return CompletableFuture.completedFuture(chosen);
              return rate(chosen.get(), job);
            });
  }

  /**
   * The puzzle with its right moves, or empty when several moves will do or nothing is at stake.
   *
   * @param looked how many visits a move needs before its score counts
   */
  static Optional<Puzzle> choose(Puzzle open, StudyAnswer answer, int looked) {
    StudyAnswer.Move best = answer.best().orElse(null);
    GoPosition position = open.position();
    int width = position.width();
    int height = position.height();
    if (best == null || StudyQuery.point(best.move(), width, height) < 0) return Optional.empty();
    List<Integer> right = new ArrayList<>();
    // One visit says little, but where all other moves lose, the search spreads over them so.
    boolean spread = answer.moves().stream().allMatch(m -> m == best || m.visits() < 2);
    double second = Double.NEGATIVE_INFINITY;
    double secondWinrate = 0;
    for (StudyAnswer.Move move : answer.moves()) {
      int point = StudyQuery.point(move.move(), width, height);
      if (move == best || move.lead() >= best.lead() - AS_GOOD && move.visits() >= looked) {
        if (point >= 0) right.add(point);
      } else if (spread || move.visits() >= Math.min(looked, 2)) {
        second = Math.max(second, move.lead());
        secondWinrate = Math.max(secondWinrate, move.winrate());
      }
    }
    if (right.size() > 2 || Double.isInfinite(second)) return Optional.empty();
    double gap = best.lead() - second;
    double won = best.winrate() - secondWinrate;
    boolean far = gap >= GAP && won >= WINRATE_GAP;
    if (!far && (gap < CLOSE_GAP || won < CLOSE_WINRATE_GAP)) return Optional.empty();
    return Optional.of(
        new Puzzle(
            open.game(), right, best.line(), gap, open.rating(), open.phase(), open.japanese()));
  }

  private CompletableFuture<Optional<Puzzle>> rate(Puzzle puzzle, StudyEngine.Job job) {
    List<CompletableFuture<HumanView>> asked =
        RANKS.stream().map(rank -> lens.view(puzzle.query(), rank.profile(), job)).toList();
    return CompletableFuture.allOf(asked.toArray(new CompletableFuture<?>[0]))
        .thenApply(
            all -> {
              double[] shares = new double[RANKS.size()];
              int width = puzzle.position().width();
              int height = puzzle.position().height();
              for (int i = 0; i < shares.length; i++) {
                HumanView view = asked.get(i).join();
                for (int point : puzzle.right()) {
                  shares[i] += view.share(StudyQuery.name(point, width, height));
                }
              }
              int rating = rating(shares);
              return rating < 0
                  ? Optional.empty()
                  : Optional.of(
                      new Puzzle(
                          puzzle.game(),
                          puzzle.right(),
                          puzzle.line(),
                          puzzle.gap(),
                          rating,
                          puzzle.phase(),
                          puzzle.japanese()));
            });
  }

  /**
   * The rating of a player who finds the move half of the time, from how often each of {@link
   * #RANKS} does; -1 when beginners know it or not even 9 dans find it.
   */
  static int rating(double[] shares) {
    int strongest = shares.length - 1;
    if (shares[0] > EASY || shares[strongest] < FAIR) return -1;
    // Each rank by itself says where half of its players would find it, on the rating's own
    // curve; the ones near one half say it best.
    double sum = 0;
    double weights = 0;
    for (int i = 0; i < shares.length; i++) {
      double share = Math.max(0.02, Math.min(0.98, shares[i]));
      double weight = share * (1 - share);
      double at = PuzzleRating.of(RANKS.get(i)) - 400 * Math.log10(share / (1 - share));
      sum += weight * at;
      weights += weight;
    }
    return (int) Math.round(sum / weights);
  }
}
