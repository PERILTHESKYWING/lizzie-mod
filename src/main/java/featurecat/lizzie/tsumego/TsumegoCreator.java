package featurecat.lizzie.tsumego;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Makes life-and-death problems the way a composer does: sketch a corner shape, solve it, pick the
 * answer that is the most tesuji-like, then move stones until that answer is the only first move
 * and every main-line defence has one refutation. Finally drops stones the problem does not need.
 *
 * <p>Black is always to play: to kill (Black attacks) or to live (White attacks). Every result is
 * proven by {@link TsumegoSolver}; a ko answer is kept only when no clean result exists, and it is
 * labelled as ko.
 *
 * <p>Not thread-safe; one creator per thread.
 */
public final class TsumegoCreator {
  private static final Logger LOG = LoggerFactory.getLogger(TsumegoCreator.class);

  public enum Goal {
    KILL,
    LIVE
  }

  static final int SIZE = CornerSeed.SIZE;
  private static final byte BLACK = TsumegoPosition.BLACK;
  private static final byte WHITE = TsumegoPosition.WHITE;

  /** Most empty points of room for the defender: more and the exact search gets slow. */
  static final int MAX_ROOM = 18;

  /** Fewest moves of Black's in the main line until the status is settled. */
  static final int MIN_BLACK_MOVES = 3;

  /** Longest main line kept, in moves of both sides. */
  static final int MAX_LINE = 15;

  /** Rounds of stone edits tried to make the answer unique. */
  static final int MAX_EDIT_ROUNDS = 6;

  /** Edits tried per round before giving up on the round. */
  static final int EDITS_PER_ROUND = 60;

  /** Sketches drawn per attempt; the one that looks most like a real problem is used. */
  static final int SKETCHES = 24;

  private final Random random;
  private final TsumegoSolver solver;
  private final ShapeStyle style = ShapeStyle.standard();
  private final BooleanSupplier cancelled;
  private long attempts;

  /**
   * @param seed random seed (the same seed makes the same problems)
   * @param nodesPerSearch node budget of one proof search; shapes that need more are dropped
   */
  public TsumegoCreator(long seed, long nodesPerSearch, BooleanSupplier cancelled) {
    this.random = new Random(seed);
    this.solver = new TsumegoSolver(nodesPerSearch, 18);
    this.cancelled = cancelled;
    solver.setCancelled(cancelled);
  }

  /** Seeds tried so far. */
  public long attempts() {
    return attempts;
  }

  /** Tries seeds until one makes a problem; null when cancelled first. */
  public CreatedProblem create() {
    return create(n -> {});
  }

  /**
   * Tries seeds until one makes a problem; null when cancelled first. {@code attemptDone} gets the
   * number of seeds tried after each one.
   */
  public CreatedProblem create(LongConsumer attemptDone) {
    long start = System.nanoTime();
    int failures = 0;
    while (!cancelled.getAsBoolean()) {
      CreatedProblem problem;
      try {
        problem = attempt();
      } catch (RuntimeException | StackOverflowError e) {
        // One odd shape must not end the search; a steady stream of failures is a real bug.
        LOG.warn("A tsumego attempt failed", e);
        if (++failures >= MAX_FAILURES) {
          throw new IllegalStateException("tsumego attempts keep failing", e);
        }
        continue;
      }
      attemptDone.accept(attempts);
      if (problem != null && !cancelled.getAsBoolean()) {
        return problem.withStats(attempts, (System.nanoTime() - start) / 1_000_000L);
      }
    }
    return null;
  }

  /** Failed attempts (exceptions) after which {@link #create} gives up. */
  static final int MAX_FAILURES = 20;

  /** Node budget of one proof search while making problems: bigger shapes are dropped. */
  static final long NODES_PER_SEARCH = 100_000;

  /**
   * A pool maker: each call makes one problem from a fresh random seed, turned to a random corner,
   * as SGF.
   */
  public static ProblemPool.Maker maker(TsumegoSgf.Wording wording, String application) {
    return (cancelled, attemptDone) -> {
      Random r = new Random();
      CreatedProblem p =
          new TsumegoCreator(r.nextLong(), NODES_PER_SEARCH, cancelled).create(attemptDone);
      return p == null ? null : TsumegoSgf.write(p.turned(r.nextInt(8)), wording, application);
    };
  }

  /** One seed: a problem, or null when the shape did not give one. */
  CreatedProblem attempt() {
    attempts++;
    Goal goal = random.nextInt(5) < 3 ? Goal.KILL : Goal.LIVE;
    byte attacker = goal == Goal.KILL ? BLACK : WHITE;
    byte[] stones = sketch(attacker);
    return stones == null ? null : fromSeed(stones, goal);
  }

  /**
   * The sketch that looks most like a real problem among {@link #SKETCHES} random ones that shut
   * the defender in; null when none does.
   */
  byte[] sketch(byte attacker) {
    byte defender = (byte) (3 - attacker);
    byte[] best = null;
    double bestStyle = Double.NEGATIVE_INFINITY;
    for (int i = 0; i < SKETCHES; i++) {
      byte[] s = CornerSeed.next(random, attacker);
      if (s == null || !contained(s, defender)) {
        continue;
      }
      double v = style.score(s, SIZE);
      if (v > bestStyle) {
        best = s;
        bestStyle = v;
      }
    }
    return best;
  }

  /**
   * The composer's steps on one sketched shape: solve it, pick the most tesuji-like answer, edit
   * until that answer is unique, drop unneeded stones, try to make it harder. Null when the shape
   * does not give a problem worth showing.
   */
  CreatedProblem fromSeed(byte[] stones, Goal goal) {
    byte attacker = goal == Goal.KILL ? BLACK : WHITE;
    Check first = check(stones, attacker, goal, null);
    if (first == null) {
      return null;
    }
    int[] target = pickTarget(first.position, first.solution.correctMoves());
    if (target == null) {
      return null;
    }
    Check c = check(stones, attacker, goal, target);
    if (c == null) {
      return null;
    }
    c = makeUnique(c, attacker, goal, target);
    // Trimming and deepening are the slow part: only promising problems get them.
    if (c == null
        || cancelled.getAsBoolean()
        || c.blackMoves() < MIN_BLACK_MOVES - 1
        || !interestingFirstMove(c, target)) {
      return null;
    }
    c = trim(c, attacker, goal, target);
    c = deepen(c, attacker, goal, target);
    if (!interesting(c, target)) {
      return null;
    }
    return build(c, goal, target);
  }

  /** What the solver says about one set of stones, for one goal and (optionally) one answer. */
  static final class Check {
    final byte[] stones;
    final TsumegoPosition position;
    final TsumegoSolution solution;

    /** The main line from the first move until the status is settled; entries are {x, y}. */
    final List<int[]> line;

    /** Other correct moves of Black's: at the first move and at each main-line turn. */
    final List<int[]> alternatives;

    Check(
        byte[] stones,
        TsumegoPosition position,
        TsumegoSolution solution,
        List<int[]> line,
        List<int[]> alternatives) {
      this.stones = stones;
      this.position = position;
      this.solution = solution;
      this.line = line;
      this.alternatives = alternatives;
    }

    int defects() {
      return alternatives.size();
    }

    int blackMoves() {
      return (line.size() + 1) / 2;
    }
  }

  /**
   * Solves the stones and walks the main line; null when they do not make a problem for {@code
   * goal} (an illegal or open shape, too much room, the search ran out, the goal is not the best
   * result, White to play would not do better, or {@code target} is not a correct answer).
   */
  Check check(byte[] stones, byte attacker, Goal goal, int[] target) {
    byte defender = (byte) (3 - attacker);
    if (!CornerSeed.acceptable(stones, defender)
        || !contained(stones, defender)
        || !looksLikeAProblem(stones, attacker)) {
      return null;
    }
    TsumegoPosition position = region(stones, attacker);
    if (room(position) > MAX_ROOM) {
      return null;
    }
    TsumegoOutcome best = solver.evaluate(position, BLACK);
    if (!best.complete() || !fits(goal, best)) {
      return null;
    }
    if (target != null
        && !Boolean.TRUE.equals(solver.moveReaches(position, BLACK, target[0], target[1], best))) {
      return null;
    }
    if (settled(position, goal, best)) {
      return null;
    }
    TsumegoSolution solution = solver.solve(position, BLACK, best);
    if (!solution.complete()) {
      return null;
    }
    List<int[]> correct = solution.correctMoves();
    if (correct.isEmpty() || (target != null && indexOf(correct, target) < 0)) {
      return null;
    }
    int[] first = target != null ? target : correct.get(0);
    List<int[]> alternatives = new ArrayList<>();
    for (int[] m : correct) {
      if (m[0] != first[0] || m[1] != first[1]) {
        alternatives.add(m);
      }
    }
    List<int[]> line = new ArrayList<>();
    if (!walk(position, solution.best(), goal, first, line, alternatives)) {
      return null;
    }
    return new Check(stones, position, solution, line, alternatives);
  }

  /**
   * Plays the main line from {@code first}: White's toughest resistance, then Black's proven
   * answer, until the status is settled, a ko starts, or the line gets too long. Adds Black's other
   * correct moves at each turn to {@code alternatives}. False when a search ran out of budget.
   */
  private boolean walk(
      TsumegoPosition root,
      TsumegoOutcome best,
      Goal goal,
      int[] first,
      List<int[]> line,
      List<int[]> alternatives) {
    TsumegoPosition p = root;
    int[] blackMove = first;
    while (true) {
      boolean ko = makesKo(p, blackMove[0], blackMove[1], BLACK);
      p = p.play(blackMove[0], blackMove[1], BLACK);
      if (p == null) {
        return false;
      }
      line.add(new int[] {blackMove[0], blackMove[1]});
      if (ko || line.size() >= MAX_LINE || p.targetsGone()) {
        return true;
      }
      TsumegoOutcome afterBlack = solver.evaluate(p, WHITE);
      if (!afterBlack.complete()) {
        return false;
      }
      List<int[]> whiteLine = solver.mainLine(p, WHITE, afterBlack);
      if (whiteLine.isEmpty() || whiteLine.get(0) == null || whiteLine.get(0)[2] == 1) {
        return true;
      }
      int[] reply = whiteLine.get(0);
      boolean whiteKo = makesKo(p, reply[0], reply[1], WHITE);
      TsumegoPosition next = p.play(reply[0], reply[1], WHITE);
      if (next == null) {
        return true;
      }
      // Settled: Black could leave it now and White, playing again, still gets nothing better.
      TsumegoOutcome whiteAgain = solver.evaluate(next, WHITE);
      if (!whiteAgain.complete()) {
        return false;
      }
      if (!betterForWhite(goal, whiteAgain, best)) {
        return true;
      }
      line.add(new int[] {reply[0], reply[1]});
      if (whiteKo || line.size() >= MAX_LINE) {
        return true;
      }
      p = next;
      TsumegoSolution s = solver.solve(p, BLACK);
      if (!s.complete() || s.correctMoves().isEmpty()) {
        return false;
      }
      int[] pick = s.mainLine().isEmpty() ? null : s.mainLine().get(0);
      if (pick == null || indexOf(s.correctMoves(), pick) < 0) {
        pick = s.correctMoves().get(0);
      }
      for (int[] m : s.correctMoves()) {
        if (m[0] != pick[0] || m[1] != pick[1]) {
          alternatives.add(m);
        }
      }
      blackMove = pick;
    }
  }

  /** Edits stones near the other correct moves until the answer is unique; null if it fails. */
  private Check makeUnique(Check c, byte attacker, Goal goal, int[] target) {
    for (int round = 0; round < MAX_EDIT_ROUNDS && c.defects() > 0; round++) {
      List<byte[]> edits = editsNear(c.stones, c.alternatives, attacker, target);
      Check better = null;
      int tried = 0;
      for (byte[] e : edits) {
        if (cancelled.getAsBoolean() || tried++ >= EDITS_PER_ROUND) {
          break;
        }
        Check n = check(e, attacker, goal, target);
        if (n != null && n.defects() < c.defects()) {
          better = n;
          break;
        }
      }
      if (better == null) {
        return null;
      }
      c = better;
    }
    return c.defects() == 0 ? c : null;
  }

  /** Stones tried by {@link #trim}. */
  static final int TRIM_TRIES = 12;

  /**
   * Drops attacker stones the problem does not need, one at a time, keeping it unique and as long:
   * first the wall's bulk away from the defender's room, then the rest, at most {@link
   * #TRIM_TRIES}.
   */
  private Check trim(Check c, byte attacker, Goal goal, int[] target) {
    List<Integer> bulk = new ArrayList<>();
    List<Integer> rest = new ArrayList<>();
    for (int i = 0; i < c.stones.length; i++) {
      if (c.stones[i] == attacker) {
        (c.position.inRegion(i % SIZE, i / SIZE) ? rest : bulk).add(i);
      }
    }
    Collections.shuffle(bulk, random);
    Collections.shuffle(rest, random);
    List<Integer> order = new ArrayList<>(bulk);
    order.addAll(rest);
    for (int i : order.subList(0, Math.min(TRIM_TRIES, order.size()))) {
      if (cancelled.getAsBoolean()) {
        break;
      }
      byte[] e = c.stones.clone();
      e[i] = TsumegoPosition.EMPTY;
      if (style.score(e, SIZE) < style.score(c.stones, SIZE)) {
        // Real problems keep the stones that make the position look like a game; only drop
        // stones whose loss does not make it look less like one.
        continue;
      }
      Check n = check(e, attacker, goal, target);
      if (n != null
          && n.defects() == 0
          && n.blackMoves() >= c.blackMoves()
          && n.solution.best().kind() == c.solution.best().kind()) {
        c = n;
      }
    }
    return c;
  }

  /** Edits tried to make a finished problem harder. */
  static final int DEEPEN_TRIES = 15;

  /**
   * Makes the problem harder the way a composer does: tries single-stone edits next to the defender
   * and keeps one when the problem stays unique and gets a longer main line or more tempting wrong
   * moves. Then drops stones that became unnecessary.
   */
  private Check deepen(Check c, byte attacker, Goal goal, int[] target) {
    int score = difficulty(c, target);
    boolean changed = false;
    for (int i = 0; i < DEEPEN_TRIES && !cancelled.getAsBoolean(); i++) {
      List<byte[]> edits =
          editsNear(c.stones, defenderStones(c.stones, attacker), attacker, target);
      if (edits.isEmpty()) {
        break;
      }
      Check n = check(edits.get(0), attacker, goal, target);
      if (n == null || n.defects() > 0 || n.solution.best().kind() != c.solution.best().kind()) {
        continue;
      }
      int s = difficulty(n, target);
      if (s > score) {
        c = n;
        score = s;
        changed = true;
      }
    }
    return changed ? trim(c, attacker, goal, target) : c;
  }

  /**
   * A rough difficulty score until problems are rated by a human-like engine: a long main line, a
   * tesuji first move, more sacrifices and placements along the line, and wrong first moves that
   * nearly work (they get ko or seki instead of the clean result).
   */
  int difficulty(Check c, int[] target) {
    int score = 3 * c.blackMoves();
    TsumegoPosition p = c.position;
    for (int i = 0; i < c.line.size(); i++) {
      int[] m = c.line.get(i);
      byte colour = i % 2 == 0 ? BLACK : WHITE;
      if (colour == BLACK) {
        score += Math.max(0, MoveShape.of(p, m[0], m[1], BLACK).tesujiScore());
      }
      p = p.play(m[0], m[1], colour);
      if (p == null) {
        break;
      }
    }
    for (int[] m : plausibleWrongMoves(c)) {
      TsumegoPosition after = c.position.play(m[0], m[1], BLACK);
      if (after == null) {
        continue;
      }
      TsumegoOutcome o = solver.evaluate(after, WHITE);
      TsumegoOutcome.Kind k = o.kind();
      boolean near =
          k == TsumegoOutcome.Kind.KO
              || k == TsumegoOutcome.Kind.KO_FOR_SEKI
              || (k == TsumegoOutcome.Kind.SEKI && c.solution.best().kind() != k);
      score += near ? 2 : 0;
    }
    return score;
  }

  private static List<int[]> defenderStones(byte[] stones, byte attacker) {
    List<int[]> out = new ArrayList<>();
    for (int i = 0; i < stones.length; i++) {
      if (stones[i] == 3 - attacker) {
        out.add(new int[] {i % SIZE, i / SIZE});
      }
    }
    return out;
  }

  /** Single-stone changes around {@code spots}: add a stone of either colour, or take one off. */
  private List<byte[]> editsNear(byte[] stones, List<int[]> spots, byte attacker, int[] target) {
    double floor = style.score(stones, SIZE) - STYLE_SLACK;
    List<byte[]> out = new ArrayList<>();
    boolean[] seen = new boolean[stones.length];
    for (int[] s : spots) {
      for (int dy = -1; dy <= 1; dy++) {
        for (int dx = -1; dx <= 1; dx++) {
          int x = s[0] + dx;
          int y = s[1] + dy;
          if (x < 0 || y < 0 || x > CornerSeed.MAX_BOX || y > CornerSeed.MAX_BOX) {
            continue;
          }
          int i = y * SIZE + x;
          if (seen[i] || (x == target[0] && y == target[1])) {
            continue;
          }
          seen[i] = true;
          if (stones[i] == TsumegoPosition.EMPTY) {
            for (byte colour : new byte[] {attacker, (byte) (3 - attacker)}) {
              byte[] e = stones.clone();
              e[i] = colour;
              addIfNatural(out, e, floor);
            }
          } else {
            byte[] e = stones.clone();
            e[i] = TsumegoPosition.EMPTY;
            addIfNatural(out, e, floor);
          }
        }
      }
    }
    Collections.shuffle(out, random);
    return out;
  }

  /**
   * How far one edit may lower the shape's look ({@link ShapeStyle} score): edits are how a sketch
   * becomes a problem, but each one that looks unlike a real problem makes the result look made up.
   */
  static final double STYLE_SLACK = 0.08;

  /** Shapes below this look made up (about the lowest sixth of the 101weiqi problems read). */
  static final double MIN_STYLE = 0.2;

  private void addIfNatural(List<byte[]> out, byte[] stones, double floor) {
    if (style.score(stones, SIZE) >= floor) {
      out.add(stones);
    }
  }

  /**
   * The most tesuji-like correct move: a sacrifice or a placement beats a plain hane, and a capture
   * or a move far from the stones is never picked. Null when no move qualifies.
   */
  int[] pickTarget(TsumegoPosition position, List<int[]> correct) {
    int[] best = null;
    int bestScore = Integer.MIN_VALUE;
    for (int[] m : correct) {
      int score = MoveShape.of(position, m[0], m[1], BLACK).tesujiScore();
      if (score > bestScore || (score == bestScore && random.nextBoolean())) {
        best = m;
        bestScore = score;
      }
    }
    return bestScore <= MoveShape.DULL ? null : best;
  }

  /** Whether the finished problem is worth showing. */
  private boolean interesting(Check c, int[] target) {
    return c.blackMoves() >= MIN_BLACK_MOVES
        && interestingFirstMove(c, target)
        && style.score(c.stones, SIZE) >= MIN_STYLE;
  }

  /**
   * A first move worth a problem: not a capture or a plain solid move, among several tempting wrong
   * moves (a hard problem is not one obvious area to play in).
   */
  private boolean interestingFirstMove(Check c, int[] target) {
    MoveShape shape = MoveShape.of(c.position, target[0], target[1], BLACK);
    return !shape.captures()
        && shape.tesujiScore() > MoveShape.DULL
        && plausibleWrongMoves(c).size() >= 3;
  }

  /** Wrong first moves a strong player would look at: next to the defender or inside its room. */
  List<int[]> plausibleWrongMoves(Check c) {
    List<int[]> out = new ArrayList<>();
    for (int[] m : c.solution.wrongMoves()) {
      if (MoveShape.of(c.position, m[0], m[1], BLACK).nearDefender()) {
        out.add(m);
      }
    }
    return out;
  }

  private CreatedProblem build(Check c, Goal goal, int[] target) {
    List<CreatedProblem.Variation> wrong = new ArrayList<>();
    List<int[]> tempting = plausibleWrongMoves(c);
    Collections.shuffle(tempting, random);
    for (int[] m : tempting) {
      if (wrong.size() >= 4) {
        break;
      }
      TsumegoPosition after = c.position.play(m[0], m[1], BLACK);
      if (after == null) {
        continue;
      }
      TsumegoOutcome result = solver.evaluate(after, WHITE);
      if (!result.complete()) {
        continue;
      }
      List<int[]> line = new ArrayList<>();
      line.add(new int[] {m[0], m[1]});
      for (int[] step : solver.mainLine(after, WHITE, result)) {
        if (step == null || line.size() >= 8) {
          break;
        }
        line.add(new int[] {step[0], step[1]});
      }
      wrong.add(new CreatedProblem.Variation(line, result));
    }
    return CreatedProblem.of(
        c.stones,
        c.position.attacker(),
        goal,
        c.solution.best(),
        new CreatedProblem.Variation(c.line, c.solution.best()),
        wrong,
        MoveShape.of(c.position, target[0], target[1], BLACK).tags());
  }

  /** Whether {@code outcome} with Black to play is a success for {@code goal}. */
  static boolean fits(Goal goal, TsumegoOutcome outcome) {
    switch (outcome.kind()) {
      case CLEAN_KILL:
        return goal == Goal.KILL;
      case KO:
        // A direct ko (or better) for the side to play, never an approach ko it must win.
        return goal == Goal.KILL ? outcome.killThreats() <= 1 : outcome.killThreats() >= 0;
      case SEKI:
      case KO_FOR_SEKI:
      case CLEAN_LIFE:
        return goal == Goal.LIVE;
      default:
        return false;
    }
  }

  /** True when White to play would not do better: the problem is already decided. */
  private boolean settled(TsumegoPosition position, Goal goal, TsumegoOutcome best) {
    TsumegoOutcome whiteFirst = solver.evaluate(position, WHITE);
    return !whiteFirst.complete() || !betterForWhite(goal, whiteFirst, best);
  }

  private static boolean betterForWhite(Goal goal, TsumegoOutcome white, TsumegoOutcome black) {
    int c = white.compareForAttacker(black);
    // For a kill White defends (better = worse for the attacker); for life White attacks.
    return goal == Goal.KILL ? c > 0 : c < 0;
  }

  /** Most groups of defender stones (diagonal links count as connected). */
  static final int MAX_DEFENDER_GROUPS = 3;

  /** Most groups of attacker stones: the surrounding wall plus a couple of stones inside. */
  static final int MAX_ATTACKER_GROUPS = 4;

  /**
   * Shape rules for a problem that looks like one from a book: the defender is at most {@link
   * #MAX_DEFENDER_GROUPS} groups covering at least {@link #MIN_DEFENDER_SPAN} rows and columns, the
   * attacker a loose wall of at most {@link #MAX_ATTACKER_GROUPS} groups, and no stone is far from
   * the fight (every stone is near a stone of the other colour).
   */
  static boolean looksLikeAProblem(byte[] stones, byte attacker) {
    byte defender = (byte) (3 - attacker);
    if (groups(stones, defender) > MAX_DEFENDER_GROUPS
        || groups(stones, attacker) > MAX_ATTACKER_GROUPS
        || !spans(stones, defender, MIN_DEFENDER_SPAN)) {
      return false;
    }
    for (int i = 0; i < stones.length; i++) {
      if (stones[i] != TsumegoPosition.EMPTY && !near(stones, i, (byte) (3 - stones[i]), 2)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Fewest rows and columns the defender's stones cover: thinner groups are snakes along the edge
   * (93% of the 101weiqi boards read cover at least 3 by 3).
   */
  static final int MIN_DEFENDER_SPAN = 3;

  private static boolean spans(byte[] stones, byte colour, int span) {
    int minX = SIZE, minY = SIZE, maxX = -1, maxY = -1;
    for (int i = 0; i < stones.length; i++) {
      if (stones[i] == colour) {
        minX = Math.min(minX, i % SIZE);
        maxX = Math.max(maxX, i % SIZE);
        minY = Math.min(minY, i / SIZE);
        maxY = Math.max(maxY, i / SIZE);
      }
    }
    return maxX - minX + 1 >= span && maxY - minY + 1 >= span;
  }

  /** Groups of {@code colour}, where stones touching along a side or a corner are connected. */
  static int groups(byte[] stones, byte colour) {
    boolean[] seen = new boolean[stones.length];
    int[] stack = new int[stones.length];
    int count = 0;
    for (int i = 0; i < stones.length; i++) {
      if (stones[i] != colour || seen[i]) {
        continue;
      }
      count++;
      int top = 0;
      stack[top++] = i;
      seen[i] = true;
      while (top > 0) {
        int p = stack[--top];
        int x = p % SIZE;
        int y = p / SIZE;
        for (int dy = -1; dy <= 1; dy++) {
          for (int dx = -1; dx <= 1; dx++) {
            int nx = x + dx;
            int ny = y + dy;
            if (nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE) {
              continue;
            }
            int q = ny * SIZE + nx;
            if (stones[q] == colour && !seen[q]) {
              seen[q] = true;
              stack[top++] = q;
            }
          }
        }
      }
    }
    return count;
  }

  private static boolean near(byte[] stones, int i, byte colour, int distance) {
    int x0 = i % SIZE;
    int y0 = i / SIZE;
    for (int y = Math.max(0, y0 - distance); y <= Math.min(SIZE - 1, y0 + distance); y++) {
      for (int x = Math.max(0, x0 - distance); x <= Math.min(SIZE - 1, x0 + distance); x++) {
        if (stones[y * SIZE + x] == colour) {
          return true;
        }
      }
    }
    return false;
  }

  /** Empty points the defender could use: the room its zones give it in the region. */
  static int room(TsumegoPosition position) {
    SearchBoard board = new SearchBoard(position);
    boolean[] relevant = new boolean[board.size()];
    board.relevantPoints(relevant);
    int n = 0;
    for (boolean r : relevant) {
      n += r ? 1 : 0;
    }
    return n;
  }

  /**
   * True when the attacker's stones visibly shut the defender in, the way a book problem does:
   * walking from the defender's stones over empty points never reaches the edge of the attacker's
   * box. An empty point next to two attacker stones (a one-space jump or a diagonal step), or next
   * to one on the first line, counts as closed: the attacker blocks there at once. Most 5d+
   * problems pass this (530 of the 627 read from 101weiqi screenshots), and the solver's region,
   * which gives everything outside the stones' box to the attacker, matches the board shown only
   * when it holds.
   */
  static boolean contained(byte[] stones, byte defender) {
    return reach(stones, defender) != null;
  }

  /**
   * The defender's stones and the empty points it reaches without crossing a closed point (see
   * {@link #contained}); null when it reaches the edge of the attacker's box or has no stones.
   */
  static boolean[] reach(byte[] stones, byte defender) {
    byte attacker = (byte) (3 - defender);
    int maxX = -1;
    int maxY = -1;
    for (int y = 0; y < SIZE; y++) {
      for (int x = 0; x < SIZE; x++) {
        if (stones[y * SIZE + x] == attacker) {
          maxX = Math.max(maxX, x);
          maxY = Math.max(maxY, y);
        }
      }
    }
    boolean[] seen = new boolean[stones.length];
    int[] stack = new int[stones.length];
    int top = 0;
    for (int i = 0; i < stones.length; i++) {
      if (stones[i] == defender) {
        seen[i] = true;
        stack[top++] = i;
      }
    }
    if (top == 0) {
      return null;
    }
    while (top > 0) {
      int p = stack[--top];
      int x = p % SIZE;
      int y = p / SIZE;
      if (x >= maxX || y >= maxY) {
        return null;
      }
      int[] next = {p - 1, p + 1, p - SIZE, p + SIZE};
      boolean[] ok = {x > 0, x < SIZE - 1, y > 0, y < SIZE - 1};
      for (int k = 0; k < 4; k++) {
        int q = next[k];
        if (ok[k]
            && !seen[q]
            && stones[q] != attacker
            && (stones[q] == defender || !closed(stones, q, attacker))) {
          seen[q] = true;
          stack[top++] = q;
        }
      }
    }
    return seen;
  }

  /**
   * The region the solver uses: the stones' box with the outside given to the attacker, opened one
   * line behind every point of the box's border that the defender can push into (a gap the shut-in
   * rule counts as closed), so the attacker has to show that it really can block there.
   */
  static TsumegoPosition region(byte[] stones, byte attacker) {
    TsumegoPosition box = TsumegoPosition.fromBoard(SIZE, SIZE, stones, attacker, 1);
    boolean[] reach = reach(stones, (byte) (3 - attacker));
    if (reach == null) {
      return box;
    }
    boolean[] gaps = new boolean[stones.length];
    for (int i = 0; i < stones.length; i++) {
      int x = i % SIZE;
      int y = i / SIZE;
      if (stones[i] != TsumegoPosition.EMPTY || !box.inRegion(x, y)) {
        continue;
      }
      boolean near = reach[i];
      boolean border = false;
      int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      for (int[] dd : d) {
        int nx = x + dd[0];
        int ny = y + dd[1];
        if (nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE) {
          continue;
        }
        near |= reach[ny * SIZE + nx];
        border |= !box.inRegion(nx, ny);
      }
      gaps[i] = near && border;
    }
    return box.openedAt(gaps);
  }

  /** An empty point the attacker closes at once: two attacker neighbours, or one on the edge. */
  private static boolean closed(byte[] stones, int p, byte attacker) {
    int x = p % SIZE;
    int y = p / SIZE;
    int n = 0;
    n += x > 0 && stones[p - 1] == attacker ? 1 : 0;
    n += x < SIZE - 1 && stones[p + 1] == attacker ? 1 : 0;
    n += y > 0 && stones[p - SIZE] == attacker ? 1 : 0;
    n += y < SIZE - 1 && stones[p + SIZE] == attacker ? 1 : 0;
    boolean edge = x == 0 || y == 0 || x == SIZE - 1 || y == SIZE - 1;
    return n >= 2 || (n == 1 && edge);
  }

  static boolean makesKo(TsumegoPosition position, int x, int y, byte colour) {
    SearchBoard board = new SearchBoard(position);
    return board.play(board.pointAt(x, y), colour, true) && board.koPoint() >= 0;
  }

  static int indexOf(List<int[]> moves, int[] m) {
    for (int i = 0; i < moves.size(); i++) {
      if (moves.get(i)[0] == m[0] && moves.get(i)[1] == m[1]) {
        return i;
      }
    }
    return -1;
  }
}
