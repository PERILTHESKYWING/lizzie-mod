package featurecat.lizzie.tsumego;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Exact, ko-aware life-and-death solver.
 *
 * <p>Instead of a fixed number of ko threats (which scores 缓气劫 like 净杀 when the attacker gets
 * plenty), the solver asks how many threats each result needs. It proves "the attacker wins" for a
 * few threat balances (none for the attacker against threats without end for the defender, the
 * reverse, and a binary search in between) and reports the smallest balance that works as a {@link
 * TsumegoOutcome}.
 *
 * <p>Not thread-safe; one solver per thread. Each search stops after {@code nodesPerSearch} nodes
 * and the result is then marked incomplete.
 */
public final class TsumegoSolver {
  private final long nodesPerSearch;
  private final TranspositionTable table;
  private BooleanSupplier cancelled = () -> false;
  private long nodesUsed;

  /**
   * @param nodesPerSearch node budget of one proof search
   * @param tableLog2 the transposition table holds {@code 2 << tableLog2} entries (24 bytes each)
   */
  public TsumegoSolver(long nodesPerSearch, int tableLog2) {
    this.nodesPerSearch = nodesPerSearch;
    this.table = new TranspositionTable(tableLog2);
  }

  /** Checked between searches; when it returns true the remaining work is skipped. */
  public void setCancelled(BooleanSupplier cancelled) {
    this.cancelled = cancelled;
  }

  /** Nodes searched since this solver was made. */
  public long nodesUsed() {
    return nodesUsed;
  }

  /** The outcome of {@code position} with {@code toMove} to play. */
  public TsumegoOutcome evaluate(TsumegoPosition position, byte toMove) {
    table.clear();
    SearchBoard board = new SearchBoard(position);
    return evaluate(board, toMove);
  }

  private TsumegoOutcome evaluate(SearchBoard board, byte toMove) {
    Sweep kill = new Sweep(board, toMove, false);
    int killThreats = kill.threshold();
    if (killThreats == UNDECIDED) {
      return TsumegoOutcome.unknown();
    }
    if (killThreats != TsumegoOutcome.NEVER) {
      return new TsumegoOutcome(killThreats, killThreats, true);
    }
    Sweep seki = new Sweep(board, toMove, true);
    int sekiThreats = seki.threshold();
    if (sekiThreats == UNDECIDED) {
      return TsumegoOutcome.unknown();
    }
    return new TsumegoOutcome(TsumegoOutcome.NEVER, sekiThreats, true);
  }

  /**
   * Solves the problem: its best result for {@code toMove}, the moves that reach it, a main line.
   */
  public TsumegoSolution solve(TsumegoPosition position, byte toMove) {
    return solve(position, toMove, null);
  }

  /** {@link #solve(TsumegoPosition, byte)} when {@code known} (if not null) is already the best. */
  TsumegoSolution solve(TsumegoPosition position, byte toMove, TsumegoOutcome known) {
    table.clear();
    SearchBoard board = new SearchBoard(position);
    TsumegoOutcome best = known != null ? known : evaluate(board, toMove);
    List<int[]> correct = new ArrayList<>();
    List<int[]> wrong = new ArrayList<>();
    List<int[]> unknown = new ArrayList<>();
    if (best.complete()) {
      boolean attackerToMove = toMove == board.attacker;
      byte other = (byte) (3 - toMove);
      boolean[] relevant = new boolean[board.size()];
      board.relevantPoints(relevant);
      for (int y = 0; y < board.height; y++) {
        for (int x = 0; x < board.width; x++) {
          int p = board.point(x, y);
          if (!relevant[p] || board.isOwnEyeLike(p, toMove)) {
            continue;
          }
          if (!board.play(p, toMove, false)) {
            continue;
          }
          Boolean reaches = cancelled.getAsBoolean() ? null : reaches(board, other, best);
          board.undo();
          int[] xy = {board.x(p), board.y(p)};
          if (reaches == null) {
            unknown.add(xy);
          } else if (reaches && !failedOutright(best, attackerToMove)) {
            correct.add(xy);
          } else {
            wrong.add(xy);
          }
        }
      }
    }
    List<int[]> line = best.complete() ? mainLine(board, toMove, best) : Collections.emptyList();
    return new TsumegoSolution(best, correct, wrong, unknown, line, nodesUsed);
  }

  /**
   * Whether {@code toMove} playing at (x, y) still reaches {@code best}, the position's best
   * outcome for {@code toMove}; false for an illegal move, null when the search ran out of budget.
   */
  Boolean moveReaches(TsumegoPosition position, byte toMove, int x, int y, TsumegoOutcome best) {
    if (!position.inRegion(x, y) || position.stoneAt(x, y) != TsumegoPosition.EMPTY) {
      return Boolean.FALSE;
    }
    table.clear();
    SearchBoard board = new SearchBoard(position);
    if (!board.play(board.pointAt(x, y), toMove, false)) {
      return Boolean.FALSE;
    }
    Boolean r = reaches(board, (byte) (3 - toMove), best);
    board.undo();
    return r;
  }

  /** True when no move can succeed: a kill problem that lives cleanly, or the reverse. */
  private static boolean failedOutright(TsumegoOutcome best, boolean attackerToMove) {
    TsumegoOutcome.Kind kind = best.kind();
    return attackerToMove
        ? kind == TsumegoOutcome.Kind.CLEAN_LIFE
        : kind == TsumegoOutcome.Kind.CLEAN_KILL;
  }

  /**
   * Whether the position after a first move (with {@code toMove} now to play) is still worth {@code
   * best} to the player who made that move; null when the search ran out of budget.
   */
  private Boolean reaches(SearchBoard board, byte toMove, TsumegoOutcome best) {
    boolean moverIsAttacker = toMove != board.attacker;
    int k = best.killThreats();
    if (k != TsumegoOutcome.NEVER) {
      Sweep kill = new Sweep(board, toMove, false);
      if (moverIsAttacker) {
        // The attacker's move is as good as the best one when it still kills at k.
        return kill.winsAt(k);
      }
      // The defender's move is as good when the attacker still needs k: it must not win at k - 1.
      if (k == TsumegoOutcome.ALWAYS) {
        return Boolean.TRUE;
      }
      Boolean below = kill.winsAt(k == -TsumegoOutcome.RANGE ? ALWAYS_BELOW : k - 1);
      return below == null ? null : !below;
    }
    Sweep kill = new Sweep(board, toMove, false);
    Boolean killsSomehow = kill.winsAt(TsumegoOutcome.NEVER - 1);
    if (killsSomehow == null) {
      return null;
    }
    if (killsSomehow) {
      // Best was "no kill at all": the attacker's move is worse, the defender's move fails.
      return Boolean.FALSE;
    }
    int s = best.sekiThreats();
    Sweep seki = new Sweep(board, toMove, true);
    if (moverIsAttacker) {
      return s == TsumegoOutcome.NEVER ? Boolean.TRUE : seki.winsAt(s);
    }
    if (s == TsumegoOutcome.ALWAYS) {
      return Boolean.TRUE;
    }
    Boolean below = seki.winsAt(s == -TsumegoOutcome.RANGE ? ALWAYS_BELOW : s - 1);
    return below == null ? null : !below;
  }

  /**
   * A main line from {@code position} with {@code toMove} to play, for the outcome {@link
   * #evaluate} gave it: the winner's proven moves against the loser's toughest resistance. Entries
   * as in {@link TsumegoSolution#mainLine()}.
   */
  List<int[]> mainLine(TsumegoPosition position, byte toMove, TsumegoOutcome best) {
    if (!best.complete()) {
      return Collections.emptyList();
    }
    table.clear();
    return mainLine(new SearchBoard(position), toMove, best);
  }

  private List<int[]> mainLine(SearchBoard board, byte toMove, TsumegoOutcome best) {
    boolean seki = best.killThreats() == TsumegoOutcome.NEVER;
    int s = seki ? best.sekiThreats() : best.killThreats();
    int[] counts = counters(s);
    if (best.kind() == TsumegoOutcome.Kind.KO || best.kind() == TsumegoOutcome.Kind.KO_FOR_SEKI) {
      // Give both sides one more threat at the same balance, so the line shows the ko being
      // fought (a retake after a threat) instead of a side that simply has none.
      counts = new int[] {counts[0] + 1, counts[1] + 1};
    }
    ProofSearch search = new ProofSearch(board, table, seki, nodesPerSearch, cancelled);
    ProofSearch.State root = new ProofSearch.State(toMove, counts[0], counts[1], false);
    search.prove(toMove, counts[0], counts[1], false);
    nodesUsed += search.nodes();
    List<int[]> line = new ArrayList<>();
    for (int[] step : search.mainLine(root, 60)) {
      int move = step[0];
      line.add(move == ProofSearch.PASS ? null : new int[] {board.x(move), board.y(move), step[1]});
    }
    return line;
  }

  private static final int UNDECIDED = Integer.MIN_VALUE + 1;

  /** A threat balance below every searched one: the defender has threats without end. */
  private static final int ALWAYS_BELOW = Integer.MIN_VALUE + 2;

  /** Attacker and defender threat counts for a balance of {@code s} (attacker minus defender). */
  private static int[] counters(int s) {
    if (s == TsumegoOutcome.ALWAYS || s == ALWAYS_BELOW) {
      return new int[] {0, ProofSearch.MANY};
    }
    if (s >= TsumegoOutcome.NEVER - 1) {
      return new int[] {ProofSearch.MANY, 0};
    }
    return s >= 0 ? new int[] {s, 0} : new int[] {0, -s};
  }

  /** Proof searches of one position and one goal at different threat balances. */
  private final class Sweep {
    private final SearchBoard board;
    private final byte toMove;
    private final boolean sekiCountsForAttacker;

    /** A verdict that no ko decided, so it holds at every threat balance; null until one. */
    private Boolean anyBalance;

    Sweep(SearchBoard board, byte toMove, boolean sekiCountsForAttacker) {
      this.board = board;
      this.toMove = toMove;
      this.sekiCountsForAttacker = sekiCountsForAttacker;
    }

    /** Whether the attacker wins at balance {@code s}; null when undecided. */
    Boolean winsAt(int s) {
      if (s == ALWAYS_BELOW) {
        s = TsumegoOutcome.ALWAYS;
      }
      if (anyBalance != null) {
        return anyBalance;
      }
      if (cancelled.getAsBoolean()) {
        return null;
      }
      int[] c = counters(s);
      ProofSearch search =
          new ProofSearch(board, table, sekiCountsForAttacker, nodesPerSearch, cancelled);
      ProofSearch.Verdict v = search.prove(toMove, c[0], c[1], false);
      nodesUsed += search.nodes();
      if (v == ProofSearch.Verdict.UNKNOWN) {
        return null;
      }
      boolean wins = v == ProofSearch.Verdict.ATTACKER_WINS;
      if (!search.koSeen()) {
        anyBalance = wins;
      }
      return wins;
    }

    /**
     * The smallest balance at which the attacker wins: {@link TsumegoOutcome#ALWAYS}, a value in
     * [-RANGE, RANGE + 1] (RANGE + 1 meaning "more than RANGE"), {@link TsumegoOutcome#NEVER}, or
     * {@link #UNDECIDED}.
     */
    int threshold() {
      Boolean clean = winsAt(TsumegoOutcome.ALWAYS);
      if (clean == null) {
        return UNDECIDED;
      }
      if (clean) {
        return TsumegoOutcome.ALWAYS;
      }
      Boolean ever = winsAt(TsumegoOutcome.NEVER - 1);
      if (ever == null) {
        return UNDECIDED;
      }
      if (!ever) {
        return TsumegoOutcome.NEVER;
      }
      int lo = -TsumegoOutcome.RANGE;
      int hi = TsumegoOutcome.RANGE + 1;
      // Invariant: wins at hi (treated as true beyond RANGE), smallest winning value in [lo, hi].
      while (lo < hi) {
        int mid = Math.floorDiv(lo + hi, 2);
        Boolean w = winsAt(mid);
        if (w == null) {
          return UNDECIDED;
        }
        if (w) {
          hi = mid;
        } else {
          lo = mid + 1;
        }
      }
      return lo;
    }
  }
}
