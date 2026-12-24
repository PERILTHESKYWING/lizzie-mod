package featurecat.lizzie.ask;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.practice.Chain;
import featurecat.lizzie.study.LocalLine;
import featurecat.lizzie.study.Region;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

/**
 * What is wrong with a move, found by playing it: the answer, the points it costs, and the groups
 * that live or die because of it.
 */
public final class WhyNot {
  /**
   * Stones whose fate the move decides.
   *
   * @param black whose they are
   * @param dies whether they die after the move; otherwise they come alive
   */
  public record Fate(boolean black, boolean dies, Set<Integer> stones) {
    public Fate {
      stones = Set.copyOf(stones);
    }

    /** One of the stones to name the group by: the one closest to its middle. */
    public int name(int width) {
      return new Region(stones.stream().sorted().toList(), 0).middle(width);
    }
  }

  /**
   * @param move the move asked about
   * @param black who plays it
   * @param best the best move there is
   * @param lost the points the move gives away against it, never negative
   * @param line what follows, the move first
   * @param better what follows the best move, itself first
   * @param fates the groups it decides, the biggest first
   * @param areas where the points go, the most first; empty when none are lost to speak of
   */
  public record Reason(
      String move,
      boolean black,
      String best,
      double lost,
      List<String> line,
      List<String> better,
      List<Fate> fates,
      List<Region> areas) {
    public Reason {
      line = List.copyOf(line);
      better = List.copyOf(better);
      fates = List.copyOf(fates);
      areas = List.copyOf(areas);
    }

    /** A line of its own is only worth showing when something is lost. */
    public boolean isGood() {
      return lost < FINE;
    }
  }

  /** A move that gives away less is as good as any. */
  static final double FINE = 0.8;

  /** So much of a line is shown. */
  static final int LINE = 8;

  /** KataGo has to be this sure that a group is alive, or dead. */
  private static final double SURE = 0.4;

  private static final double CHANGE = 0.3;

  private final StudyEngine engine;
  private final int visits;

  public WhyNot(StudyEngine engine) {
    this(engine, 240);
  }

  WhyNot(StudyEngine engine, int visits) {
    this.engine = engine;
    this.visits = visits;
  }

  /** Whether {@code move} can be played in {@code position} at all. */
  public static boolean isLegal(StudyQuery position, String move) {
    GoPosition board = position.position();
    int point = StudyQuery.point(move, board.width(), board.height());
    return point >= 0
        && board.isLegal(point, board.isBlackToMove() ? GoPosition.BLACK : GoPosition.WHITE);
  }

  public CompletableFuture<Reason> ask(StudyQuery position, String move, StudyEngine.Job job) {
    CompletableFuture<StudyAnswer> now = engine.ask(position.visits(visits), job);
    CompletableFuture<StudyAnswer> after =
        engine.ask(position.play(move).visits(visits).ownership(), job);
    return now.thenCompose(
        root -> {
          String best = root.best().map(StudyAnswer.Move::move).orElse(move);
          if (best.equalsIgnoreCase(move)) {
            return after.thenApply(answer -> reason(position, move, best, answer, answer));
          }
          return engine
              .ask(position.play(best).visits(visits).ownership(), job)
              .thenCombine(after, (good, bad) -> reason(position, move, best, good, bad));
        });
  }

  /**
   * @param good what is known after the best move, from the opponent's side
   * @param bad the same after the move asked about
   */
  static Reason reason(
      StudyQuery query, String move, String best, StudyAnswer good, StudyAnswer bad) {
    GoPosition position = query.position();
    boolean black = position.isBlackToMove();
    int width = position.width();
    double lost = Math.max(0, bad.bestLead() - good.bestLead());
    int size = width * position.height();
    List<Fate> fates = new ArrayList<>();
    List<Region> areas = List.of();
    if (lost >= FINE && good.ownership().length == size && bad.ownership().length == size) {
      fates = fates(position, black, good.ownership(), bad.ownership());
      double[] gone = new double[size];
      for (int i = 0; i < size; i++) gone[i] = bad.ownership()[i] - good.ownership()[i];
      List<Region> all = Region.all(gone, width, CHANGE, Math.max(1, 0.25 * lost));
      areas = all.subList(0, Math.min(2, all.size()));
    }
    return new Reason(
        move,
        black,
        best,
        lost,
        line(move, bad, position),
        line(best, good, position),
        fates,
        areas);
  }

  private static List<String> line(String first, StudyAnswer after, GoPosition board) {
    List<String> line = new ArrayList<>();
    line.add(first);
    after.best().ifPresent(reply -> line.addAll(reply.line()));
    return LocalLine.of(line, board.width(), board.height(), LINE);
  }

  /** The groups that are alive after one move and dead after the other. */
  private static List<Fate> fates(GoPosition position, boolean black, double[] good, double[] bad) {
    List<Fate> fates = new ArrayList<>();
    for (Chain chain : Chain.all(position)) {
      boolean mine = (chain.colour() == GoPosition.BLACK) == black;
      // From the side of the stones: how much they hold their own points.
      double before = 0;
      double after = 0;
      for (int stone : chain.stones()) {
        before += (mine ? -good[stone] : good[stone]) / chain.stones().size();
        after += (mine ? -bad[stone] : bad[stone]) / chain.stones().size();
      }
      boolean dies = before > SURE && after < -SURE;
      boolean lives = before < -SURE && after > SURE;
      if (!dies && !lives) continue;
      join(fates, chain, dies, position.width());
    }
    fates.sort(Comparator.comparingInt(f -> -f.stones().size()));
    return fates;
  }

  /** Chains of a colour near each other with the same fate are one group to a player. */
  private static void join(List<Fate> fates, Chain chain, boolean dies, int width) {
    boolean black = chain.colour() == GoPosition.BLACK;
    Set<Integer> stones = new TreeSet<>(chain.stones());
    for (int i = fates.size() - 1; i >= 0; i--) {
      Fate other = fates.get(i);
      if (other.black() != black || other.dies() != dies) continue;
      boolean near =
          other.stones().stream()
              .anyMatch(a -> chain.stones().stream().anyMatch(b -> Region.isNear(a, b, width, 2)));
      if (near) {
        stones.addAll(other.stones());
        fates.remove(i);
      }
    }
    fates.add(new Fate(black, dies, stones));
  }
}
