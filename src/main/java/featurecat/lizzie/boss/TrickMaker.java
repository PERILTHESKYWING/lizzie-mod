package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.mygames.AnalysedGame;
import featurecat.lizzie.practice.Puzzle;
import featurecat.lizzie.practice.PuzzleFinder;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.LocalLine;
import featurecat.lizzie.study.MoveCheck;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Makes offers of the Fox: out of a puzzle, by asking what players of a rank would like to play
 * there, or out of a mistake the player once made.
 */
public final class TrickMaker {
  /** Less than this is no trick, only a slow move. */
  static final double COST = 3;

  /** A move this close to the best one is right too. */
  private static final double AS_GOOD = 1;

  /** A bait is a move that this share of the players likes. */
  private static final double NATURAL = 0.1;

  /** Even an honest offer has to be a move that somebody would think of. */
  private static final double THINKABLE = 0.03;

  /** So many moves of what happens then are shown. */
  private static final int SHOWN = 7;

  private final StudyEngine engine;
  private final HumanLens lens;
  private final int visits;

  public TrickMaker(StudyEngine engine, HumanLens lens, int visits) {
    this.engine = engine;
    this.lens = lens;
    this.visits = visits;
  }

  /** The trick in {@code puzzle}: the wrong move that players of {@code rank} like best. */
  public CompletableFuture<Optional<Trick>> trick(
      Puzzle puzzle, StudyRank rank, StudyEngine.Job job) {
    return lens.view(puzzle.query(), rank.profile(), job)
        .thenCompose(
            view -> {
              int width = puzzle.game().start().width();
              int height = puzzle.game().start().height();
              for (String move : view.shares().keySet()) {
                int point = StudyQuery.point(move, width, height);
                if (view.share(move) < NATURAL) break;
                if (point < 0 || puzzle.right().contains(point)) continue;
                return MoveCheck.of(engine, puzzle.query(), move, visits, job)
                    .thenApply(check -> trick(puzzle, point, check));
              }
              return CompletableFuture.completedFuture(Optional.<Trick>empty());
            });
  }

  private static Optional<Trick> trick(Puzzle puzzle, int bait, MoveCheck check) {
    if (check.lost() < COST) return Optional.empty();
    return Optional.of(new Trick(puzzle, bait, check.lost(), shown(puzzle, check.line()), false));
  }

  private static List<String> shown(Puzzle puzzle, List<String> line) {
    int width = puzzle.game().start().width();
    return LocalLine.of(line, width, puzzle.game().start().height(), SHOWN);
  }

  /**
   * An honest offer: the right move of {@code puzzle}, when players of {@code rank} think of it at
   * all.
   */
  public CompletableFuture<Optional<Trick>> honest(
      Puzzle puzzle, StudyRank rank, StudyEngine.Job job) {
    int width = puzzle.game().start().width();
    int height = puzzle.game().start().height();
    int right = puzzle.right().get(0);
    return lens.view(puzzle.query(), rank.profile(), job)
        .thenApply(
            view ->
                view.share(StudyQuery.name(right, width, height)) < THINKABLE
                    ? Optional.empty()
                    : Optional.of(new Trick(puzzle, right, 0, List.of(), false)));
  }

  /**
   * The offer in a mistake the player made in {@code analysed}: the move they fell for then.
   *
   * @param number the mistake's number in the game, from 1
   * @param rating how hard it is, see {@link Puzzle#rating}
   * @return empty when the game's analysis does not say clearly what would have been right
   */
  static Optional<Trick> own(AnalysedGame analysed, int number, int rating) {
    PlayedGame game = analysed.game();
    StudyAnswer before = analysed.at(number - 1);
    StudyAnswer after = analysed.at(number);
    if (number < 1 || number > game.length()) return Optional.empty();
    if (before == null || after == null || after.moves().isEmpty()) return Optional.empty();
    int width = game.start().width();
    int height = game.start().height();
    int bait = game.moves()[number - 1];
    StudyAnswer.Move best = before.best().orElseThrow();
    double lost = best.lead() + after.bestLead();
    List<Integer> right = new ArrayList<>();
    for (StudyAnswer.Move move : before.moves()) {
      int point = StudyQuery.point(move.move(), width, height);
      boolean looked = move == best || move.visits() >= Math.max(4, best.visits() / 20);
      if (looked && point >= 0 && move.lead() >= best.lead() - AS_GOOD) right.add(point);
    }
    if (bait < 0 || right.isEmpty() || right.contains(bait) || lost < COST) return Optional.empty();
    List<String> then = new ArrayList<>();
    then.add(StudyQuery.name(bait, width, height));
    then.addAll(after.best().orElseThrow().line());
    Puzzle open = PuzzleFinder.open(game, number - 1);
    Puzzle puzzle =
        new Puzzle(open.game(), right, best.line(), lost, rating, open.phase(), open.japanese());
    return Optional.of(new Trick(puzzle, bait, lost, shown(puzzle, then), true));
  }

  /** The points the move before the mistake cost whoever set the trap; 0 when nobody knows. */
  static double risked(AnalysedGame analysed, int number) {
    StudyAnswer before = analysed.at(number - 2);
    StudyAnswer after = analysed.at(number - 1);
    if (before == null || after == null) return 0;
    return Math.max(0, before.bestLead() + after.bestLead());
  }
}
