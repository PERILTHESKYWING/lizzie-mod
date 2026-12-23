package featurecat.lizzie.study;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * What the open areas of a position are worth, counted as players count them: the points between
 * the player moving first there and the opponent moving first, and who keeps the turn.
 */
public final class Worth {
  /** Who keeps the turn after playing in an area. */
  public enum Turn {
    /** Whoever plays there first gives the turn away. */
    GOTE,
    /** The player keeps the turn: the opponent has to answer. */
    SENTE,
    /** The opponent would keep the turn, so playing there first takes that away. */
    REVERSE,
    /** Whoever plays there first keeps the turn. */
    BOTH
  }

  /**
   * An open area.
   *
   * @param move the best move there for the side to move
   * @param points how much territory changes hands, in points
   * @param lead the lead of the side to move after that move
   * @param area the points it is about
   */
  public record Spot(String move, double points, Turn turn, double lead, Region area) {}

  static final int MOST = 6;

  /** Two moves this near fight for the same area. */
  static final int NEAR = 4;

  /** Smaller areas are not worth a word. */
  static final double LEAST = 0.8;

  /** Ownership that changes less than this is noise. */
  private static final double CHANGE = 0.2;

  /** Leaving a move unanswered costs at least this much when it was sente. */
  private static final double HAS_TO_ANSWER = 1.0;

  /** KataGo's instinct gives a move worth asking about at least this. */
  private static final double INSTINCT = 0.004;

  private final StudyEngine engine;
  private final int visits;

  public Worth(StudyEngine engine) {
    this(engine, 160);
  }

  Worth(StudyEngine engine, int visits) {
    this.engine = engine;
    this.visits = visits;
  }

  /** The open areas of {@code position}, the one with the best move first. */
  public CompletableFuture<List<Spot>> spots(StudyQuery position, StudyEngine.Job job) {
    CompletableFuture<StudyAnswer> mine =
        engine.ask(position.visits(visits).ownership().policy(), job);
    CompletableFuture<StudyAnswer> theirs =
        engine.ask(position.play("pass").visits(visits).ownership().policy(), job);
    return mine.thenCombine(theirs, (a, b) -> candidates(position, a, b))
        .thenCompose(
            moves -> {
              List<CompletableFuture<Spot>> asked = new ArrayList<>();
              for (String move : moves) {
                boolean searched =
                    bySize(mine.join()).stream().anyMatch(m -> m.move().equals(move));
                asked.add(spot(position, move, searched, theirs.join(), job));
              }
              return GameStudy.all(asked);
            })
        .thenApply(Worth::settle);
  }

  /** The moves to ask about: the engine's own, then what either side's instinct wants. */
  static List<String> candidates(StudyQuery position, StudyAnswer mine, StudyAnswer theirs) {
    int width = position.width();
    int height = position.height();
    List<Integer> chosen = new ArrayList<>();
    for (StudyAnswer.Move move : bySize(mine)) {
      add(chosen, StudyQuery.point(move.move(), width, height), width);
    }
    double[] wish = new double[width * height];
    for (int i = 0; i < wish.length; i++) {
      double own = i < mine.policy().length ? mine.policy()[i] : -1;
      double other = i < theirs.policy().length ? theirs.policy()[i] : -1;
      wish[i] = own < 0 ? -1 : Math.max(own, other);
    }
    List<Integer> points = new ArrayList<>();
    for (int i = 0; i < wish.length; i++) if (wish[i] >= INSTINCT) points.add(i);
    points.sort(Comparator.comparingDouble(i -> -wish[i]));
    for (int point : points) add(chosen, point, width);
    return chosen.stream().map(p -> StudyQuery.name(p, width, height)).toList();
  }

  /**
   * The moves searched enough to judge, the one with the most points first: a side that is winning
   * anyway is content with a safe move, which says little about sizes.
   */
  private static List<StudyAnswer.Move> bySize(StudyAnswer answer) {
    int most = answer.moves().stream().mapToInt(StudyAnswer.Move::visits).max().orElse(0);
    return answer.moves().stream()
        .filter(m -> m.visits() >= Math.max(2, most / 10))
        .sorted(Comparator.comparingDouble(m -> -m.lead()))
        .toList();
  }

  private static void add(List<Integer> chosen, int point, int width) {
    if (point < 0 || chosen.size() >= MOST) return;
    for (int other : chosen) if (Region.isNear(point, other, width, NEAR)) return;
    chosen.add(point);
  }

  /**
   * @param searched whether the search has already found {@code move} the best one in its area
   */
  private CompletableFuture<Spot> spot(
      StudyQuery position, String move, boolean searched, StudyAnswer theirs, StudyEngine.Job job) {
    int width = position.width();
    int height = position.height();
    int point = StudyQuery.point(move, width, height);
    List<String> local = new ArrayList<>();
    for (int p : Region.near(point, width, height, NEAR)) {
      if (p < theirs.policy().length && theirs.policy()[p] >= 0) {
        local.add(StudyQuery.name(p, width, height));
      }
    }
    if (local.isEmpty()) return CompletableFuture.completedFuture(null);
    StudyQuery passed = position.play("pass");
    CompletableFuture<Played> first =
        searched ? play(position, move, job) : play(position, local, job);
    CompletableFuture<Played> second = play(passed, local, job);
    return first.thenCombine(
        second,
        (mine, other) ->
            mine == null || other == null
                ? null
                : spot(
                    mine.move(),
                    StudyQuery.point(mine.move(), width, height),
                    mine.answer(),
                    other.answer(),
                    width,
                    height));
  }

  /** A move and the answer about the position after it. */
  private record Played(String move, StudyAnswer answer) {}

  private CompletableFuture<Played> play(StudyQuery from, String move, StudyEngine.Job job) {
    return engine
        .ask(from.play(move).visits(visits / 2).ownership(), job)
        .thenApply(answer -> new Played(move, answer));
  }

  /** Plays the best of {@code moves}; null when that is to pass. */
  private CompletableFuture<Played> play(StudyQuery from, List<String> moves, StudyEngine.Job job) {
    return engine
        .ask(from.only(moves).visits(Math.max(16, visits / 5)), job)
        .thenCompose(
            answer -> {
              List<StudyAnswer.Move> best = bySize(answer);
              if (best.isEmpty() || "pass".equals(best.get(0).move())) {
                return CompletableFuture.completedFuture(null);
              }
              return play(from, best.get(0).move(), job);
            });
  }

  /**
   * @param mine the answer after the player's move, with the opponent to move
   * @param other the answer after the opponent's move, with the player to move
   */
  static Spot spot(
      String move, int point, StudyAnswer mine, StudyAnswer other, int width, int height) {
    double[] change = new double[width * height];
    for (int i = 0; i < change.length; i++) {
      change[i] = -mine.ownership()[i] - other.ownership()[i];
    }
    Region area = Region.around(change, width, point, CHANGE);
    boolean sente = answered(mine, point, area, width, height);
    boolean theirSente = answered(other, point, area, width, height);
    // A move made in gote is one stone more on the board, which is no territory.
    double points = area.sum() - (sente ? 0 : 1) - (theirSente ? 0 : 1);
    Turn turn = sente ? theirSente ? Turn.BOTH : Turn.SENTE : theirSente ? Turn.REVERSE : Turn.GOTE;
    return new Spot(move, points, turn, -mine.bestLead(), area);
  }

  /**
   * Whether the side to move has to answer in the area, anything else costing too much, and has the
   * last move there: only then does the other side keep the turn.
   */
  private static boolean answered(
      StudyAnswer answer, int point, Region area, int width, int height) {
    List<StudyAnswer.Move> moves = bySize(answer);
    if (moves.isEmpty()) return false;
    double local = Double.NEGATIVE_INFINITY;
    double elsewhere = Double.NEGATIVE_INFINITY;
    for (StudyAnswer.Move move : answer.moves()) {
      if (isHere(move.move(), point, area, width, height)) local = Math.max(local, move.lead());
      else elsewhere = Math.max(elsewhere, move.lead());
    }
    if (!isHere(moves.get(0).move(), point, area, width, height)) return false;
    if (local - elsewhere < HAS_TO_ANSWER) return false;
    int here = 0;
    List<String> line = moves.get(0).line();
    while (here < line.size() && isHere(line.get(here), point, area, width, height)) here++;
    return here == line.size() || here % 2 == 1;
  }

  private static boolean isHere(String move, int point, Region area, int width, int height) {
    int at = StudyQuery.point(move, width, height);
    return at >= 0 && (Region.isNear(at, point, width, NEAR) || area.contains(at));
  }

  /** Best move first, without areas seen twice or too small to matter. */
  static List<Spot> settle(List<Spot> spots) {
    List<Spot> kept = new ArrayList<>();
    spots.stream()
        .filter(s -> s != null && s.points() >= LEAST && !s.area().isEmpty())
        .sorted(Comparator.comparingDouble(s -> -s.lead()))
        .forEach(
            s -> {
              if (kept.stream().noneMatch(k -> k.area().overlap(s.area()) > 0.5)) kept.add(s);
            });
    return kept;
  }
}
