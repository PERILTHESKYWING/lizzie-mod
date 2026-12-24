package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Finds moves worth reading ahead in real games: played close together, with stones touching, and
 * leading to something that can be asked about. Captures and liberties follow from the rules alone;
 * life and the next move are KataGo's to judge.
 */
public final class ReadingFinder {
  /** A run of moves of a game with how much happens in it. */
  record Run(int from, int length, double worth) {}

  private static final int EARLIEST = 16;
  private static final int VISITS = 120;

  /** The next move has to be this much better than playing elsewhere. */
  private static final double URGENT = 3;

  /** A move this close to the best one is right too. */
  static final double AS_GOOD = 1;

  /** How sure KataGo has to be of a group. */
  private static final double SURE = 0.88;

  private final Random random;

  public ReadingFinder(Random random) {
    this.random = random;
  }

  /** The runs of {@code length} moves that stay together and touch stones, the best first. */
  static List<Run> runs(PlayedGame game, int length) {
    List<Run> runs = new ArrayList<>();
    int width = game.start().width();
    int height = game.start().height();
    int reach = 6 + length / 3;
    GoPosition position = game.after(0);
    boolean[] touching = new boolean[game.length()];
    boolean[] captures = new boolean[game.length()];
    for (int i = 0; i < game.length(); i++) {
      int move = game.moves()[i];
      if (move >= 0) touching[i] = touches(position, move);
      int stones = stones(position);
      position.play(move, game.colour(i));
      captures[i] = stones(position) <= stones && move >= 0;
    }
    for (int from = EARLIEST; from + length < game.length(); from++) {
      int left = width;
      int right = -1;
      int top = height;
      int bottom = -1;
      double worth = 0;
      boolean ok = true;
      for (int i = from; i < from + length && ok; i++) {
        int move = game.moves()[i];
        ok = move >= 0 && (i == from || game.black()[i] != game.black()[i - 1]);
        if (!ok) break;
        left = Math.min(left, move % width);
        right = Math.max(right, move % width);
        top = Math.min(top, move / width);
        bottom = Math.max(bottom, move / width);
        ok = right - left < reach && bottom - top < reach;
        worth += (touching[i] ? 1.0 : 0) / length + (captures[i] ? 0.5 : 0);
      }
      if (ok && worth >= 0.6) runs.add(new Run(from, length, Math.min(worth, 2)));
    }
    runs.sort(Comparator.comparingDouble(run -> -run.worth()));
    return runs;
  }

  private static int stones(GoPosition position) {
    int count = 0;
    for (byte cell : position.copyCells()) if (cell != GoPosition.EMPTY) count++;
    return count;
  }

  private static boolean touches(GoPosition position, int move) {
    int width = position.width();
    int x = move % width;
    int y = move / width;
    for (int dy = -1; dy <= 1; dy++) {
      for (int dx = -1; dx <= 1; dx++) {
        int nx = x + dx;
        int ny = y + dy;
        if (nx < 0 || ny < 0 || nx >= width || ny >= position.height()) continue;
        if (position.get(ny * width + nx) != GoPosition.EMPTY) return true;
      }
    }
    return false;
  }

  /** A question about {@code length} moves of {@code game} that the rules alone answer, if any. */
  public Optional<Reading> find(PlayedGame game, int length) {
    List<Run> runs = runs(game, length);
    if (runs.isEmpty()) return Optional.empty();
    List<Run> best = new ArrayList<>(runs.subList(0, Math.max(1, (runs.size() + 2) / 3)));
    java.util.Collections.shuffle(best, random);
    for (Run run : best) {
      Optional<Reading> captured = captured(game, run);
      Optional<Reading> liberties = liberties(game, run);
      if (captured.isPresent() && (liberties.isEmpty() || random.nextInt(3) > 0)) return captured;
      if (liberties.isPresent()) return liberties;
    }
    return Optional.empty();
  }

  static Optional<Reading> captured(PlayedGame game, Run run) {
    GoPosition before = game.after(run.from());
    GoPosition position = before.copy();
    Set<Integer> gone = new HashSet<>();
    boolean seen = false;
    for (int i = run.from(); i < run.from() + run.length(); i++) {
      GoPosition last = position.copy();
      position.play(game.moves()[i], game.colour(i));
      for (int p = 0; p < position.width() * position.height(); p++) {
        if (last.get(p) != GoPosition.EMPTY && position.get(p) == GoPosition.EMPTY) {
          gone.add(p);
          seen |= before.get(p) == last.get(p);
        }
      }
    }
    if (!seen) return Optional.empty(); // only stones that were never on the board to click
    return Optional.of(
        new Reading(Reading.Kind.CAPTURED, game, run.from(), run.length(), -1, gone, gone.size()));
  }

  Optional<Reading> liberties(PlayedGame game, Run run) {
    GoPosition before = game.after(run.from());
    GoPosition after = game.after(run.from() + run.length());
    Set<Integer> played = new HashSet<>();
    for (int i = run.from(); i < run.from() + run.length(); i++) played.add(game.moves()[i]);
    List<Integer> marks = new ArrayList<>();
    List<Integer> counts = new ArrayList<>();
    for (Chain chain : Chain.all(after)) {
      int count = chain.liberties().size();
      if (count > Reading.MANY + 1) continue;
      int mark = visible(chain, before);
      if (mark < 0) continue;
      if (Chain.at(before, mark).liberties().size() == count) continue;
      boolean about = chain.stones().stream().anyMatch(played::contains);
      for (int stone : chain.stones()) {
        for (int next : Chain.neighbours(stone, after.width(), after.height())) {
          about |= played.contains(next);
        }
      }
      if (!about) continue;
      marks.add(mark);
      counts.add(Math.min(count, Reading.MANY));
    }
    if (marks.isEmpty()) return Optional.empty();
    int pick = random.nextInt(marks.size());
    return Optional.of(
        new Reading(
            Reading.Kind.LIBERTIES,
            game,
            run.from(),
            run.length(),
            marks.get(pick),
            Set.of(),
            counts.get(pick)));
  }

  /** A stone of {@code chain} that is on the board before the moves too, or -1. */
  private static int visible(Chain chain, GoPosition before) {
    for (int stone : chain.stones()) if (before.get(stone) == chain.colour()) return stone;
    return -1;
  }

  /**
   * A question about {@code length} moves of {@code game} that KataGo answers: whether a group
   * lives after them, or where the next move is. Empty when it has nothing clear to say.
   */
  public CompletableFuture<Optional<Reading>> judged(
      PlayedGame game, int length, StudyEngine engine, StudyEngine.Job job) {
    List<Run> runs = runs(game, length);
    if (runs.isEmpty()) return CompletableFuture.completedFuture(Optional.empty());
    Run run = runs.get(random.nextInt(Math.max(1, runs.size() / 2)));
    String rules = game.info().rules().toLowerCase(java.util.Locale.ROOT);
    StudyQuery now =
        StudyQuery.of(
            game.after(run.from() + length),
            rules.startsWith("j") ? "japanese" : "chinese",
            game.komi(6.5));
    StudyQuery earlier =
        StudyQuery.of(
            game.after(run.from()), rules.startsWith("j") ? "japanese" : "chinese", game.komi(6.5));
    return engine
        .ask(earlier.visits(VISITS / 3).ownership(), job)
        .thenCombine(
            engine.ask(now.visits(VISITS).ownership(), job),
            (was, is) -> {
              Optional<Reading> alive = alive(game, run, was, is);
              Optional<Reading> next = next(game, run, is);
              if (alive.isPresent() && next.isPresent()) return random.nextBoolean() ? alive : next;
              return alive.isPresent() ? alive : next;
            });
  }

  static Optional<Reading> alive(PlayedGame game, Run run, StudyAnswer was, StudyAnswer is) {
    GoPosition before = game.after(run.from());
    GoPosition after = game.after(run.from() + run.length());
    int size = after.width() * after.height();
    if (was.ownership().length != size || is.ownership().length != size) return Optional.empty();
    Reading best = null;
    int largest = 2;
    for (Chain chain : Chain.all(after)) {
      int mark = visible(chain, before);
      if (mark < 0 || chain.stones().size() <= largest) continue;
      double then = owned(before, was, mark, chain.colour());
      double now = owned(after, is, mark, chain.colour());
      if (Math.abs(now) < SURE || then * now > 0 && Math.abs(then) > 0.75) continue;
      largest = chain.stones().size();
      best =
          new Reading(
              Reading.Kind.ALIVE, game, run.from(), run.length(), mark, Set.of(), now > 0 ? 1 : 0);
    }
    return Optional.ofNullable(best);
  }

  /** How much the point is the colour's own, from -1 to 1. */
  private static double owned(GoPosition position, StudyAnswer answer, int point, byte colour) {
    boolean mine = position.isBlackToMove() == (colour == GoPosition.BLACK);
    return mine ? answer.ownership()[point] : -answer.ownership()[point];
  }

  static Optional<Reading> next(PlayedGame game, Run run, StudyAnswer is) {
    GoPosition after = game.after(run.from() + run.length());
    int width = after.width();
    if (is.best().isEmpty()) return Optional.empty();
    Set<Integer> right = new HashSet<>();
    double other = Double.NEGATIVE_INFINITY;
    double best = is.bestLead();
    for (StudyAnswer.Move move : is.moves()) {
      int point = StudyQuery.point(move.move(), width, after.height());
      if (move.lead() >= best - AS_GOOD && move.visits() >= 3 && point >= 0) right.add(point);
      else if (move.visits() >= 2) other = Math.max(other, move.lead());
    }
    if (right.isEmpty() || right.size() > 2) return Optional.empty();
    if (Double.isInfinite(other) || best - other < URGENT) return Optional.empty();
    int last = game.moves()[run.from() + run.length() - 1];
    for (int point : right) {
      int apart =
          Math.max(Math.abs(point % width - last % width), Math.abs(point / width - last / width));
      if (apart > 6) return Optional.empty();
    }
    return Optional.of(
        new Reading(Reading.Kind.NEXT, game, run.from(), run.length(), -1, right, 0));
  }
}
