package featurecat.lizzie.tsumego;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A problem made by {@link TsumegoCreator}: the stones on a 19x19 board (row by row), Black to
 * play, the proven result, the main line and refutations of tempting wrong first moves. Moves are
 * {x, y} with (0, 0) at the top left.
 */
public final class CreatedProblem {
  /** A line of moves, Black first, and the result it leads to (Black to play at its start). */
  public static final class Variation {
    private final List<int[]> moves;
    private final TsumegoOutcome result;

    Variation(List<int[]> moves, TsumegoOutcome result) {
      this.moves = Collections.unmodifiableList(new ArrayList<>(moves));
      this.result = result;
    }

    public List<int[]> moves() {
      return moves;
    }

    /** The result with White to play after the line's first move. */
    public TsumegoOutcome result() {
      return result;
    }
  }

  private final byte[] stones;
  private final byte attacker;
  private final TsumegoCreator.Goal goal;
  private final TsumegoOutcome outcome;
  private final Variation solution;
  private final List<Variation> wrong;
  private final List<String> tags;
  private final long attempts;
  private final long millis;

  private CreatedProblem(
      byte[] stones,
      byte attacker,
      TsumegoCreator.Goal goal,
      TsumegoOutcome outcome,
      Variation solution,
      List<Variation> wrong,
      List<String> tags,
      long attempts,
      long millis) {
    this.stones = stones;
    this.attacker = attacker;
    this.goal = goal;
    this.outcome = outcome;
    this.solution = solution;
    this.wrong = Collections.unmodifiableList(new ArrayList<>(wrong));
    this.tags = Collections.unmodifiableList(new ArrayList<>(tags));
    this.attempts = attempts;
    this.millis = millis;
  }

  static CreatedProblem of(
      byte[] stones,
      byte attacker,
      TsumegoCreator.Goal goal,
      TsumegoOutcome outcome,
      Variation solution,
      List<Variation> wrong,
      List<String> tags) {
    return new CreatedProblem(stones.clone(), attacker, goal, outcome, solution, wrong, tags, 0, 0);
  }

  CreatedProblem withStats(long attempts, long millis) {
    return new CreatedProblem(
        stones, attacker, goal, outcome, solution, wrong, tags, attempts, millis);
  }

  /**
   * The same problem turned by one of the 8 board symmetries ({@code 0} is unchanged): bit 0
   * mirrors left-right, bit 1 top-bottom, bit 2 swaps x and y first.
   */
  public CreatedProblem turned(int symmetry) {
    int n = TsumegoCreator.SIZE;
    byte[] s = new byte[stones.length];
    for (int y = 0; y < n; y++) {
      for (int x = 0; x < n; x++) {
        int[] t = turn(x, y, symmetry);
        s[t[1] * n + t[0]] = stones[y * n + x];
      }
    }
    List<Variation> w = new ArrayList<>();
    for (Variation v : wrong) {
      w.add(turn(v, symmetry));
    }
    return new CreatedProblem(
        s, attacker, goal, outcome, turn(solution, symmetry), w, tags, attempts, millis);
  }

  private static Variation turn(Variation v, int symmetry) {
    List<int[]> moves = new ArrayList<>();
    for (int[] m : v.moves) {
      moves.add(turn(m[0], m[1], symmetry));
    }
    return new Variation(moves, v.result);
  }

  private static int[] turn(int x, int y, int symmetry) {
    int last = TsumegoCreator.SIZE - 1;
    if ((symmetry & 4) != 0) {
      int t = x;
      x = y;
      y = t;
    }
    if ((symmetry & 1) != 0) {
      x = last - x;
    }
    if ((symmetry & 2) != 0) {
      y = last - y;
    }
    return new int[] {x, y};
  }

  /** The stone at (x, y): {@link TsumegoPosition#EMPTY}, BLACK or WHITE. */
  public byte stoneAt(int x, int y) {
    return stones[y * TsumegoCreator.SIZE + x];
  }

  public int size() {
    return TsumegoCreator.SIZE;
  }

  public byte attacker() {
    return attacker;
  }

  public TsumegoCreator.Goal goal() {
    return goal;
  }

  /** The proven result with Black to play. */
  public TsumegoOutcome outcome() {
    return outcome;
  }

  /** The main line, starting with the one correct first move. */
  public Variation solution() {
    return solution;
  }

  /** Tempting wrong first moves, each with White's refutation. */
  public List<Variation> wrongMoves() {
    return wrong;
  }

  /** What the first move is: "sacrifice", "placement", "first-line". */
  public List<String> tags() {
    return tags;
  }

  /** Seeds tried before this problem came out. */
  public long attempts() {
    return attempts;
  }

  /** Time it took to make, in milliseconds. */
  public long millis() {
    return millis;
  }
}
