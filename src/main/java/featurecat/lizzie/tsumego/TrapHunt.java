package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/**
 * Turns mined positions into problems whose answer is not the obvious move. A problem is kept only
 * when:
 *
 * <ol>
 *   <li>the defender is visibly shut in ({@link #enclosed}), before and after every edit;
 *   <li>the move a 5d player plays on instinct (HumanSL's 5d profile on the bare diagram, when the
 *       engine has the human model; KataGo's own network otherwise) fails once searched (the trap a
 *       solver falls into);
 *   <li>who moves first decides the defender's fate, with the frame two lines beyond the stones
 *       (the convention of problem solvers; 101weiqi's own problems seldom keep their verdict with
 *       the frame further away, so that is only recorded, see {@link Found#shutIn});
 *   <li>another move works: the answer;
 *   <li>no other candidate works (the network's top moves and the search's own choice are each
 *       searched). When a few others work, small edits next to them (a stone added or removed) are
 *       tried until the answer stands alone, the way a composer adjusts a shape.
 * </ol>
 *
 * <p>Life is judged by {@link TsumegoJudge}: KataGo on the whole board with the problem framed.
 */
public final class TrapHunt {
  static final int SIZE = ShapeMiner.SIZE;

  /** Mean ownership of the defender's stones beyond which a result counts as clear. */
  static final double CLEAR = 0.5;

  /** Mean ownership on the losing side of zero beyond which a move clearly fails. */
  static final double FAILS = 0.3;

  /** Frame distance used to record whether the shape holds by its own walls. */
  static final int WIDE_MARGIN = 4;

  /**
   * A problem found is searched again with this many times the visits before it is kept: a short
   * search often misses a refutation (a weak engine verified only 3 in 10 of real 5d problems).
   */
  static final int CONFIRM_FACTOR = 4;

  /** How much search each check gets, and how hard the creator tries. */
  public static final class Settings {
    final int visits;
    final int candidates;
    final int editRounds;
    final int editsPerRound;
    final int maxOtherAnswers;
    final int minHumanRank;
    final int parallel;

    public Settings(
        int visits, int candidates, int editRounds, int editsPerRound, int maxOtherAnswers) {
      this(visits, candidates, editRounds, editsPerRound, maxOtherAnswers, 0);
    }

    /**
     * @param minHumanRank index in {@link #RANKS}: with a human model, problems whose first move
     *     players of a weaker rank already find by instinct are dropped
     */
    public Settings(
        int visits,
        int candidates,
        int editRounds,
        int editsPerRound,
        int maxOtherAnswers,
        int minHumanRank) {
      this.visits = visits;
      this.candidates = candidates;
      this.editRounds = editRounds;
      this.editsPerRound = editsPerRound;
      this.maxOtherAnswers = maxOtherAnswers;
      this.minHumanRank = minHumanRank;
      this.parallel = 1;
    }

    private Settings(Settings s, int parallel) {
      this.visits = s.visits;
      this.candidates = s.candidates;
      this.editRounds = s.editRounds;
      this.editsPerRound = s.editsPerRound;
      this.maxOtherAnswers = s.maxOtherAnswers;
      this.minHumanRank = s.minHumanRank;
      this.parallel = parallel;
    }

    /**
     * These settings with {@code positions} traps worked on at once: each check waits for the
     * engine, so one at a time left a GPU mostly idle.
     */
    public Settings inParallel(int positions) {
      return new Settings(this, Math.max(1, positions));
    }

    /** Traps worked on at once in the standard settings. */
    static final int PARALLEL = 6;

    /** Settings for a strong engine on a GPU: answers a 5d does not play by instinct. */
    public static Settings standard() {
      return new Settings(400, 10, 4, 6, 3, rankIndex("rank_7d")).inParallel(PARALLEL);
    }
  }

  /** HumanSL profiles from weak to strong, for {@link Found#humanRank}. */
  public static final String[] RANKS = {
    "rank_15k",
    "rank_10k",
    "rank_5k",
    "rank_2k",
    "rank_1d",
    "rank_3d",
    "rank_5d",
    "rank_7d",
    "rank_9d"
  };

  /** {@link Found#humanRank} when no human model answered. */
  public static final int NOT_RATED = -1;

  /** What {@link #humanRank} returns when not even a 9d would consider the answer. */
  static final int UNNATURAL = -2;

  /**
   * Share of a 9d's first instinct below which an answer is one no human would look at: such
   * positions are unnatural (found by elimination, not by shape), not hard in a good way.
   */
  static final float MIN_HUMAN_SHARE = 0.02f;

  /** Moves the main line must have at least (the answer included): short lines are not 5d. */
  static final int MIN_MAIN_LINE = 5;

  /**
   * Key moves (the only move that works at its step, the answer included) the main line must have
   * at least: the first move and one more, which the 5d instinct must miss ({@link #laterRank}).
   */
  static final int MIN_KEY_MOVES = 2;

  /** Whether a main line is long enough and has enough key moves to be a 5d problem. */
  static boolean deepEnough(int[] main, LineEnd end) {
    return main.length >= MIN_MAIN_LINE && end.keys.size() >= MIN_KEY_MOVES;
  }

  /**
   * Whether line {@code a} is a deeper problem than {@code b}: more key moves, or as many and
   * longer.
   */
  static boolean deeper(int[] a, LineEnd endA, int[] b, LineEnd endB) {
    int keysA = endA.keys.size();
    int keysB = endB.keys.size();
    return keysA > keysB || keysA == keysB && a.length > b.length;
  }

  static int rankIndex(String profile) {
    for (int i = 0; i < RANKS.length; i++) {
      if (RANKS[i].equals(profile)) {
        return i;
      }
    }
    throw new IllegalArgumentException(profile);
  }

  /** Counts of what passed each check, for the progress display and for tuning. */
  public static final class Stats {
    public long positions;
    public long traps;
    public long unsettled;
    public long hiddenAnswer;
    public long unique;
    public long uniqueAfterEdits;
    public long confirmed;
    public long humanEasy;
    public long loose;
    public long unnatural;
    public long shortLine;
    public long refutedLater;
    public long shallowTrap;
    public long open;
    public long copies;
    public long settled;
    public long oneHiddenMove;
    public long deepened;

    /** Problems with more second answers than the edits try to remove. */
    public long manyAnswers;

    /** Problems whose second answers the edits tried but failed to remove. */
    public long editsFailed;

    /** Positions skipped because the hunt had checked them before. */
    public long repeats;

    /**
     * Answers that fail as the file shows the problem: with the frame further away, a gap in the
     * drawn wall lets the group out.
     */
    public long notAsDrawn;

    /** Confirmed problems whose answer works only by ko or approach ko (kept, labelled). */
    public long ko;

    /**
     * Positions where the 5d instinct works, checked for a hidden second answer that edits can make
     * the only one ({@link #finish}).
     */
    public long obvious;

    /** Confirmed problems made from such a position: the instinct edited into a trap. */
    public long obviousConfirmed;

    /**
     * Positions whose 5d instinct is the only working first move, checked for a hidden later key
     * move ({@link #naturalStart}).
     */
    public long natural;

    /** Such positions dropped by the quick look: line too short or every key move instinctive. */
    public long naturalShallow;

    /** Confirmed problems that start with the natural move. */
    public long naturalConfirmed;

    /** Searches repeated with more visits because their verdict stayed open. */
    public long searchedDeeper;

    /** Positions found unsettled only by the deeper searches: the hunt dropped them before. */
    public long undecidedDeeper;

    /** Milliseconds judging whether who moves first decides ({@link #undecided}). */
    public long undecidedMillis;

    /** Milliseconds on the instincts: raw and human looks, then the search of each. */
    public long instinctMillis;

    /** Milliseconds in trap checks, added up over the checks that run side by side. */
    public long checkMillis;

    /** Changes the counts while no other thread does: traps are checked side by side. */
    public synchronized void add(Consumer<Stats> change) {
      change.accept(this);
    }

    /** Adds another's counts (one trap check's, counted on their own). */
    synchronized void plus(Stats other) {
      for (Field f : Stats.class.getFields()) {
        if (f.getType() == long.class) {
          try {
            f.setLong(this, f.getLong(this) + f.getLong(other));
          } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
          }
        }
      }
    }

    /** A copy for another thread to read. */
    public synchronized Stats copy() {
      Stats c = new Stats();
      c.plus(this);
      return c;
    }
  }

  /** A finished problem (corner at the top left), with the side to play and the goal. */
  public static final class Found {
    public final byte[] stones;
    public final byte attacker;
    public final byte toPlay;
    public final boolean kill;
    public final int answer;
    public final int instinct;
    public final float answerPrior;
    public final int[] mainLine;

    /** The instinctive move's refutation first, then other tempting moves', each a line. */
    public final List<int[]> wrongLines;

    public final List<String> edits;

    /**
     * Whether the verdict also holds with the frame four lines away: the drawn walls shut the
     * defender in by themselves. Many real problems rely on the frame (their walls are loose).
     */
    public final boolean shutIn;

    /**
     * Index in {@link #RANKS} from which every stronger HumanSL profile plays the answer as its
     * first instinct; {@code RANKS.length} when even 9d does not, {@link #NOT_RATED} without a
     * human model.
     */
    public int humanRank = NOT_RATED;

    /**
     * Moves of the answer's line played before KataGo's raw network sees that the answer works
     * ({@link #readingDepth}); -1 when not measured.
     */
    public int readingDepth = -1;

    /** Made from one of the user's samples by small changes ({@link ShapeRemix}). */
    public boolean fromSample;

    /** The sample it was made from ({@link ShapeMiner.Position#origin}), null if played anew. */
    byte[] origin;

    /** For a near miss, the rule that dropped it; null for a problem. */
    public String dropped;

    /**
     * How the answer reaches the goal: 0 cleanly, 1 by ko, 2 or 3 by an approach ko the other side
     * is one or two moves short of (缓一气劫, 缓两气劫): the fewest ko threats for the other side that make
     * it fail ({@link TrapHunt#koLevel}). XIAO accepts ko answers when labelled so.
     */
    public int koLevel;

    Found(
        byte[] stones,
        byte attacker,
        boolean kill,
        int answer,
        int instinct,
        float answerPrior,
        int[] mainLine,
        List<int[]> wrongLines,
        List<String> edits,
        boolean shutIn) {
      this.stones = stones;
      this.attacker = attacker;
      this.kill = kill;
      this.toPlay = kill ? attacker : (byte) (3 - attacker);
      this.answer = answer;
      this.instinct = instinct;
      this.answerPrior = answerPrior;
      this.mainLine = mainLine;
      this.wrongLines = Collections.unmodifiableList(new ArrayList<>(wrongLines));
      this.edits = Collections.unmodifiableList(new ArrayList<>(edits));
      this.shutIn = shutIn;
    }
  }

  private final KataGoJudge engine;
  private final TsumegoJudge judge;
  private final Settings settings;
  private final Random random;
  private final MainLines mainLines;
  private volatile Consumer<Found> nearMisses = f -> {};

  /** Hears how far each position got ({@link #onReached}). */
  interface Reached {
    void reached(ShapeMiner.Position m, byte[] shape, int level);
  }

  private volatile Reached reached = (m, shape, level) -> {};

  /** Positions checked before, as {@link #seenKey}: a hunt runs for hours on one TrapHunt. */
  private final Set<String> seen = ConcurrentHashMap.newKeySet();

  /** Positions remembered at most; the memory starts over past this. */
  static final int MAX_SEEN = 200_000;

  public TrapHunt(KataGoJudge engine, Settings settings, Random random) {
    this.engine = engine;
    this.judge = new TsumegoJudge(engine);
    this.settings = settings;
    this.random = random;
    this.mainLines = new MainLines(this, judge, settings, random);
  }

  /**
   * Checks every position for both goals (kill with the attacker first, live with the defender).
   */
  public List<Found> hunt(List<ShapeMiner.Position> mined, Stats stats) throws IOException {
    stats.add(s -> s.positions += mined.size());
    // The problem file shows no frame, so a defender that could walk out is no problem: skip it
    // before any search.
    List<ShapeMiner.Position> positions = new ArrayList<>();
    int repeated = 0;
    for (ShapeMiner.Position m : mined) {
      if (!enclosed(m.stones, (byte) (3 - m.attacker))) {
        reached.reached(m, m.stones, 0);
        continue;
      }
      // GPU run 3 checked one shape 10 times: mining and changes keep coming back to it.
      if (seen.size() >= MAX_SEEN) {
        seen.clear();
      }
      if (!seen.add(seenKey(m))) {
        repeated++;
        continue;
      }
      positions.add(m);
    }
    int open = mined.size() - positions.size() - repeated;
    int again = repeated;
    stats.add(
        s -> {
          s.open += open;
          s.repeats += again;
        });
    List<ShapeMiner.Position> judged = positions;
    long started = System.nanoTime();
    positions = undecided(positions, stats);
    long decided = System.nanoTime();
    stats.add(s -> s.undecidedMillis += (decided - started) / 1_000_000);
    Set<ShapeMiner.Position> deciding = Collections.newSetFromMap(new IdentityHashMap<>());
    deciding.addAll(positions);
    for (ShapeMiner.Position m : judged) {
      if (!deciding.contains(m)) {
        reached.reached(m, m.stones, 0);
      }
    }
    // The instinctive move of each side, from the raw network.
    List<KataGoJudge.Query> raw = new ArrayList<>();
    for (ShapeMiner.Position m : positions) {
      TsumegoJudge.Problem p = problem(m.stones, m.attacker);
      raw.add(TsumegoJudge.query(p, m.attacker, 1));
      raw.add(TsumegoJudge.query(p, (byte) (3 - m.attacker), 1));
    }
    List<KataGoJudge.Answer> rawAnswers = engine.ask(raw);
    // With a human model the instinct is a 5d player's, which the problems are meant to beat.
    List<KataGoJudge.Answer> humanAnswers = new ArrayList<>();
    if (!positions.isEmpty()) {
      List<KataGoJudge.Query> human = new ArrayList<>();
      for (ShapeMiner.Position m : positions) {
        human.add(humanQuery(m.stones, m.attacker, INSTINCT_PROFILE));
        human.add(humanQuery(m.stones, (byte) (3 - m.attacker), INSTINCT_PROFILE));
      }
      humanAnswers = engine.ask(human);
    }
    List<KataGoJudge.Query> searched = new ArrayList<>();
    List<int[]> which = new ArrayList<>();
    for (int i = 0; i < positions.size(); i++) {
      ShapeMiner.Position m = positions.get(i);
      TsumegoJudge.Problem p = problem(m.stones, m.attacker);
      for (int side = 0; side < 2; side++) {
        float[] humanPolicy = humanAnswers.get(2 * i + side).humanPolicy;
        int[] top =
            topMoves(p, humanPolicy != null ? humanPolicy : rawAnswers.get(2 * i + side).policy, 1);
        if (top.length == 0) {
          continue;
        }
        byte toPlay = side == 0 ? m.attacker : (byte) (3 - m.attacker);
        searched.add(TsumegoJudge.query(p, toPlay, settings.visits).onlyFirstMoves(top[0]));
        which.add(new int[] {i, side, top[0]});
      }
    }
    List<KataGoJudge.Answer> afterInstinct = engine.ask(searched);
    // The instinct's fate, read further where the search left it open.
    double[] lives = new double[searched.size()];
    List<TsumegoJudge.Problem> instinctProblems = new ArrayList<>();
    for (int k = 0; k < lives.length; k++) {
      ShapeMiner.Position m = positions.get(which.get(k)[0]);
      instinctProblems.add(problem(m.stones, m.attacker));
      lives[k] = TsumegoJudge.life(instinctProblems.get(k), afterInstinct.get(k));
    }
    int readAgain =
        DeeperSearch.settle(
            engine,
            instinctProblems,
            k ->
                v -> {
                  TsumegoJudge.Problem p = instinctProblems.get(k);
                  byte toPlay = which.get(k)[1] == 0 ? p.attacker : p.defender();
                  return TsumegoJudge.query(p, toPlay, v).onlyFirstMoves(which.get(k)[2]);
                },
            lives,
            settings.visits,
            screenVisits(),
            k -> {
              boolean kill = which.get(k)[1] == 0;
              return !fails(kill, lives[k]) && !works(kill, lives[k]);
            });
    long instincts = System.nanoTime();
    stats.add(
        s -> {
          s.searchedDeeper += readAgain;
          s.instinctMillis += (instincts - decided) / 1_000_000;
        });
    List<Callable<Checked>> traps = new ArrayList<>();
    List<Integer> trapOf = new ArrayList<>();
    for (int k = 0; k < searched.size(); k++) {
      ShapeMiner.Position m = positions.get(which.get(k)[0]);
      boolean kill = which.get(k)[1] == 0;
      int instinct = which.get(k)[2];
      double life = lives[k];
      if (fails(kill, life)) {
        stats.add(s -> s.traps++);
        traps.add(() -> check(m, kill, instinct, false, stats));
        trapOf.add(which.get(k)[0]);
      } else if (works(kill, life)) {
        // XIAO's own method: find the tesuji, then change the shape until it is the only answer.
        // Where the obvious move works too, it is one more second answer for the edits to remove.
        stats.add(s -> s.obvious++);
        traps.add(() -> check(m, kill, instinct, true, stats));
        trapOf.add(which.get(k)[0]);
      }
    }
    List<Checked> checked = finishAll(traps);
    Checked[] furthest = new Checked[positions.size()];
    List<Found> found = new ArrayList<>();
    for (int t = 0; t < checked.size(); t++) {
      Checked c = checked.get(t);
      if (c.found != null) {
        found.add(c.found);
      }
      int i = trapOf.get(t);
      if (furthest[i] == null || c.level > furthest[i].level) {
        furthest[i] = c;
      }
    }
    for (int i = 0; i < positions.size(); i++) {
      ShapeMiner.Position m = positions.get(i);
      Checked c = furthest[i];
      reached.reached(m, c == null ? m.stones : c.shape, c == null ? SeedPool.DECIDES : c.level);
    }
    return found;
  }

  /** What one trap check came to: the problem, if any, how far it got and with which shape. */
  private static final class Checked {
    final Found found;
    final int level;
    final byte[] shape;

    Checked(Found found, int level, byte[] shape) {
      this.found = found;
      this.level = level;
      this.shape = shape;
    }
  }

  /**
   * {@link #finish} with its own counts, which tell how far it got ({@link SeedPool}'s levels); a
   * near miss goes to {@link #onNearMiss}.
   */
  private Checked check(
      ShapeMiner.Position m, boolean kill, int instinct, boolean obvious, Stats stats)
      throws IOException {
    Stats own = new Stats();
    long started = System.nanoTime();
    Found f;
    try {
      f = finish(m, kill, instinct, obvious, own);
    } finally {
      own.checkMillis = (System.nanoTime() - started) / 1_000_000;
      stats.add(s -> s.plus(own));
    }
    if (f != null && f.dropped != null) {
      nearMisses.accept(f);
      return new Checked(null, SeedPool.NEAR, f.stones);
    }
    return new Checked(f, f != null ? SeedPool.FOUND : level(own), f != null ? f.stones : m.stones);
  }

  /**
   * How far a trap check that found nothing got, from its own counts. The sample's own problem
   * shows no tesuji of its own: kept, its changes would mostly be the sample's problem again.
   */
  static int level(Stats own) {
    if (own.copies > 0) {
      return SeedPool.UNSETTLED;
    }
    if (own.confirmed > 0) {
      return SeedPool.CONFIRMED;
    }
    if (own.unique + own.uniqueAfterEdits > 0) {
      return SeedPool.UNIQUE;
    }
    if (own.hiddenAnswer > 0 || own.natural > own.naturalShallow) {
      return SeedPool.ANSWERED;
    }
    return own.unsettled > 0 ? SeedPool.UNSETTLED : SeedPool.DECIDES;
  }

  /** A position as the hunt sees it: its stones and who attacks. */
  static String seenKey(ShapeMiner.Position m) {
    return m.attacker + Arrays.toString(m.stones);
  }

  /**
   * The positions where who moves first decides the defender's fate, searched in one batch. Changed
   * samples come without the network's quick screen and most are settled (on the CPU 9 of 128):
   * each would have cost both trap searches before {@link #finish} found that out. {@link #finish}
   * asks the same searches again and mostly gets them from the engine link's cache.
   */
  private List<ShapeMiner.Position> undecided(List<ShapeMiner.Position> positions, Stats stats)
      throws IOException {
    if (positions.isEmpty()) {
      return positions;
    }
    List<KataGoJudge.Query> queries = new ArrayList<>();
    List<TsumegoJudge.Problem> problems = new ArrayList<>();
    for (ShapeMiner.Position m : positions) {
      TsumegoJudge.Problem p =
          new TsumegoJudge.Problem(m.stones, SIZE, SIZE, m.attacker, TsumegoJudge.MARGIN);
      problems.add(p);
      queries.add(TsumegoJudge.query(p, m.attacker, settings.visits));
      queries.add(TsumegoJudge.query(p, (byte) (3 - m.attacker), settings.visits));
    }
    List<KataGoJudge.Answer> answers = engine.ask(queries);
    double[] life = new double[queries.size()];
    List<TsumegoJudge.Problem> sides = new ArrayList<>();
    for (int i = 0; i < life.length; i++) {
      sides.add(problems.get(i / 2));
      life[i] = TsumegoJudge.life(sides.get(i), answers.get(i));
    }
    boolean[] atFirst = new boolean[positions.size()];
    for (int i = 0; i < atFirst.length; i++) {
      atFirst[i] = life[2 * i] < -CLEAR && life[2 * i + 1] > CLEAR;
    }
    int repeated =
        DeeperSearch.settle(
            engine,
            sides,
            i -> v -> TsumegoJudge.query(sides.get(i), side(sides.get(i), i), v),
            life,
            settings.visits,
            screenVisits(),
            i -> DeeperSearch.pairOpen(life, i));
    List<ShapeMiner.Position> out = new ArrayList<>();
    int readDeeper = 0;
    for (int i = 0; i < positions.size(); i++) {
      if (life[2 * i] < -CLEAR && life[2 * i + 1] > CLEAR) {
        out.add(positions.get(i));
        readDeeper += atFirst[i] ? 0 : 1;
      }
    }
    int settled = positions.size() - out.size();
    int deeper = readDeeper;
    stats.add(
        s -> {
          s.settled += settled;
          s.searchedDeeper += repeated;
          s.undecidedDeeper += deeper;
        });
    return out;
  }

  /** Runs the traps' checks, {@link Settings#parallel} at a time, results in order. */
  private <T> List<T> finishAll(List<Callable<T>> traps) throws IOException {
    List<T> out = new ArrayList<>();
    if (settings.parallel <= 1 || traps.size() <= 1) {
      for (Callable<T> trap : traps) {
        try {
          out.add(trap.call());
        } catch (IOException | RuntimeException e) {
          throw e;
        } catch (Exception e) {
          throw new IOException(e);
        }
      }
      return out;
    }
    ExecutorService pool =
        Executors.newFixedThreadPool(
            Math.min(settings.parallel, traps.size()),
            r -> {
              Thread t = new Thread(r, "tsumego-hunt-check");
              t.setDaemon(true);
              t.setPriority(Thread.MIN_PRIORITY);
              return t;
            });
    try {
      for (Future<T> f : pool.invokeAll(traps)) {
        out.add(f.get());
      }
      return out;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("Interrupted", e);
    } catch (ExecutionException e) {
      if (e.getCause() instanceof IOException) {
        throw (IOException) e.getCause();
      }
      if (e.getCause() instanceof RuntimeException) {
        throw (RuntimeException) e.getCause();
      }
      throw new IOException(e.getCause());
    } finally {
      pool.shutdownNow();
    }
  }

  /**
   * Checks one trap to the end: the problem, a near miss (a problem with {@link Found#dropped}
   * set), or null where it fell out earlier, counted in {@code stats}.
   */
  private Found finish(
      ShapeMiner.Position m, boolean kill, int instinct, boolean obvious, Stats stats)
      throws IOException {
    byte attacker = m.attacker;
    byte toPlay = kill ? attacker : (byte) (3 - attacker);
    if (!unsettled(m.stones, attacker, TsumegoJudge.MARGIN)) {
      return null;
    }
    stats.add(s -> s.unsettled++);
    Tried tried = tryMoves(m.stones, attacker, toPlay, -1);
    int answer = -1;
    float prior = 2;
    for (int i = 0; i < tried.moves.length; i++) {
      if (works(kill, tried.life[i]) && tried.moves[i] != instinct && tried.prior[i] < prior) {
        prior = tried.prior[i];
        answer = tried.moves[i];
      }
    }
    boolean natural = false;
    if (answer < 0) {
      if (!obvious || !naturalStart(m.stones, attacker, kill, instinct, tried, stats)) {
        return null;
      }
      // The instinct is the answer: the problem is in a later key move ({@link #naturalStart}).
      natural = true;
      answer = instinct;
      instinct = -1;
      for (int i = 0; i < tried.moves.length; i++) {
        if (tried.moves[i] == answer) {
          prior = tried.prior[i];
        }
      }
    } else {
      stats.add(s -> s.hiddenAnswer++);
    }
    byte[] stones = m.stones;
    List<String> edits = new ArrayList<>();
    List<Integer> others = secondAnswers(stones, attacker, kill, answer, tried, settings.visits);
    if (others.isEmpty()) {
      stats.add(s -> s.unique++);
    } else if (others.size() <= settings.maxOtherAnswers) {
      for (int round = 0; round < settings.editRounds && !others.isEmpty(); round++) {
        Edit e = removeAlternative(stones, attacker, kill, answer, others);
        if (e == null) {
          break;
        }
        stones = e.stones;
        tried = e.tried;
        edits.add(e.name);
        others = secondAnswers(stones, attacker, kill, answer, tried, settings.visits);
      }
      if (!others.isEmpty()) {
        stats.add(s -> s.editsFailed++);
        return null;
      }
      stats.add(s -> s.uniqueAfterEdits++);
    } else {
      stats.add(s -> s.manyAnswers++);
      return null;
    }
    if (instinct >= 0 && stones[instinct] != TsumegoPosition.EMPTY) {
      instinct = -1;
    }
    stones = trimmed(stones, attacker, kill, answer, edits, m.origin != null);
    if (!ShapeMiner.compact(stones, (byte) (3 - attacker))) {
      stats.add(s -> s.loose++);
      return null;
    }
    if (!enclosed(stones, (byte) (3 - attacker))) {
      stats.add(s -> s.open++);
      return null;
    }
    int rank = humanRank(stones, attacker, toPlay, answer);
    if (rank == UNNATURAL) {
      stats.add(s -> s.unnatural++);
      return null;
    }
    if (rank != NOT_RATED && rank < settings.minHumanRank && !natural) {
      stats.add(s -> s.humanEasy++);
      return null;
    }
    tried = confirmed(stones, attacker, kill, answer, instinct, stats);
    if (tried == null) {
      return null;
    }
    stats.add(s -> s.confirmed++);
    if (natural) {
      stats.add(s -> s.naturalConfirmed++);
    }
    if (obvious) {
      stats.add(s -> s.obviousConfirmed++);
    }
    if (m.origin != null && solvesOrigin(m.origin, attacker, kill, answer)) {
      stats.add(s -> s.copies++);
      return null;
    }
    for (int i = 0; i < tried.moves.length; i++) {
      if (tried.moves[i] == answer) {
        prior = tried.prior[i];
      }
    }
    LineEnd end = new LineEnd();
    int[] main = mainLine(stones, attacker, kill, answer, settings.visits * CONFIRM_FACTOR, end);
    if (main == null) {
      stats.add(s -> s.refutedLater++);
      return null;
    }
    Deepened grown =
        !deepEnough(main, end) ? deepen(stones, attacker, kill, answer, main, end) : null;
    if (grown != null) {
      // The edits changed the problem: rate and confirm it again.
      stones = grown.stones;
      main = grown.main;
      end = grown.end;
      edits.addAll(grown.names);
      if (instinct >= 0 && stones[instinct] != TsumegoPosition.EMPTY) {
        instinct = -1;
      }
      rank = humanRank(stones, attacker, toPlay, answer);
      if (rank == UNNATURAL || rank != NOT_RATED && rank < settings.minHumanRank && !natural) {
        stats.add(s -> s.humanEasy++);
        return null;
      }
      tried = confirmed(stones, attacker, kill, answer, instinct, stats);
      if (tried == null) {
        return null;
      }
      for (int i = 0; i < tried.moves.length; i++) {
        if (tried.moves[i] == answer) {
          prior = tried.prior[i];
        }
      }
      stats.add(s -> s.deepened++);
    }
    // A main line that takes a ko is a ko, even one the attacker can always restart, which the
    // threat blocks do not catch.
    int koLevel = tried.koLevel == 0 && KoCapture.inLine(stones, toPlay, main) ? 1 : tried.koLevel;
    if (koLevel > 0) {
      stats.add(s -> s.ko++);
    }
    if (!deepEnough(main, end)) {
      stats.add(s -> s.shortLine++);
      Found near =
          new Found(stones, attacker, kill, answer, instinct, prior, main, List.of(), edits, false);
      near.humanRank = rank;
      near.fromSample = m.origin != null;
      near.origin = m.origin;
      near.readingDepth =
          readingDepth(stones, attacker, kill, line(stones, attacker, toPlay, answer));
      near.dropped =
          "short line ("
              + end.keys.size()
              + " of "
              + MIN_KEY_MOVES
              + " key moves), "
              + end.describe(main.length);
      near.koLevel = koLevel;
      return near;
    }
    List<int[]> wrong = new ArrayList<>();
    if (instinct >= 0) {
      int[] trap = line(stones, attacker, toPlay, instinct);
      if (seenThrough(stones, attacker, kill, trap) < MIN_DECEPTION) {
        stats.add(s -> s.shallowTrap++);
        return null;
      }
      wrong.add(trap);
    }
    int later = rank == NOT_RATED ? NOT_RATED : laterRank(stones, attacker, toPlay, main, end.keys);
    if (later != NOT_RATED && later <= rankIndex(INSTINCT_PROFILE)) {
      stats.add(s -> s.oneHiddenMove++);
      Found near =
          new Found(stones, attacker, kill, answer, instinct, prior, main, wrong, edits, false);
      near.humanRank = rank;
      near.fromSample = m.origin != null;
      near.origin = m.origin;
      near.dropped = "one hidden move";
      near.koLevel = koLevel;
      return near;
    }
    for (int move : tempting(tried, answer, instinct)) {
      if (wrong.size() >= MAX_WRONG_LINES) {
        break;
      }
      wrong.add(line(stones, attacker, toPlay, move));
    }
    boolean shutIn = unsettled(stones, attacker, WIDE_MARGIN);
    Found f =
        new Found(stones, attacker, kill, answer, instinct, prior, main, wrong, edits, shutIn);
    f.humanRank = rank == NOT_RATED ? rank : Math.max(rank, later);
    f.readingDepth = readingDepth(stones, attacker, kill, line(stones, attacker, toPlay, answer));
    f.fromSample = m.origin != null;
    f.origin = m.origin;
    f.koLevel = koLevel;
    return f;
  }

  /**
   * Whether a position whose 5d instinct is its only working first move is worth finishing as a
   * problem that starts naturally: a third of XIAO's real 5D-7D problems start with the 5d
   * instinct's move (GPU calibration, 2026-12-17), and their difficulty is a later key move. Needs
   * a human model (nothing else says which later move is hard), no other move that might work, and
   * a quick main line deep enough whose hardest key move the 5d instinct misses; the rest of {@link
   * #finish} then checks it as any problem.
   */
  private boolean naturalStart(
      byte[] stones, byte attacker, boolean kill, int instinct, Tried tried, Stats stats)
      throws IOException {
    int i = tried.indexOf(instinct);
    if (i < 0 || !works(kill, tried.life[i]) || !others(tried, instinct, kill).isEmpty()) {
      return false;
    }
    byte toPlay = kill ? attacker : (byte) (3 - attacker);
    if (humanRank(stones, attacker, toPlay, instinct) == NOT_RATED) {
      return false;
    }
    stats.add(s -> s.natural++);
    LineEnd quick = new LineEnd();
    int[] line = mainLine(stones, attacker, kill, instinct, settings.visits, quick);
    if (line == null
        || !deepEnough(line, quick)
        || laterRank(stones, attacker, toPlay, line, quick.keys) <= rankIndex(INSTINCT_PROFILE)) {
      stats.add(s -> s.naturalShallow++);
      return false;
    }
    return true;
  }

  /**
   * As {@link #humanRank} for the solver's key moves after the first, the hardest of them: a
   * problem is as hard as its hardest step, and a hidden second move makes a deeper problem. Each
   * step is shown to the human network as the diagram with the line so far played.
   *
   * <p>A problem needs one of them hidden from the 5d instinct too ({@link #INSTINCT_PROFILE}):
   * XIAO found a one-surprise find "unoriginal, I've seen a lot of similar tesujis". One textbook
   * tesuji followed by obvious moves is what problem books repeat; two surprises in one line are
   * rarer, and harder. Dropped ones go to the near misses.
   */
  int laterRank(byte[] stones, byte attacker, byte toPlay, int[] main, List<Integer> keys)
      throws IOException {
    byte[] region = problem(stones, attacker).region();
    byte[] board = stones.clone();
    List<KataGoJudge.Query> queries = new ArrayList<>();
    List<byte[]> areas = new ArrayList<>();
    List<Integer> rated = new ArrayList<>();
    for (int k = 0; k < main.length; k++) {
      // Only key moves: where several moves work, a player who picks another is not wrong.
      if (k % 2 == 0 && k > 0 && keys.contains(k)) {
        int[] before = Arrays.copyOf(main, k);
        for (String profile : RANKS) {
          queries.add(humanQuery(stones, toPlay, profile).after(before));
        }
        areas.add(current(region, board));
        rated.add(k);
      }
      ShapeMiner.place(board, main[k], k % 2 == 0 ? toPlay : (byte) (3 - toPlay));
    }
    List<KataGoJudge.Answer> answers = engine.ask(queries);
    int hardest = 0;
    for (int step = 0; step < areas.size(); step++) {
      int key = main[rated.get(step)];
      int rank = RANKS.length;
      for (int i = RANKS.length - 1; i >= 0; i--) {
        float[] human = answers.get(step * RANKS.length + i).humanPolicy;
        int[] top = human == null ? new int[0] : topMoves(areas.get(step), human, 1);
        if (top.length == 0 || top[0] != key) {
          break;
        }
        rank = i;
      }
      hardest = Math.max(hardest, rank);
    }
    return hardest;
  }

  /**
   * The weakest rank from which every stronger HumanSL profile's first instinct (one look, no
   * reading) is the answer, as an index in {@link #RANKS}; {@code RANKS.length} when none is,
   * {@link #NOT_RATED} when the engine has no human model.
   */
  int humanRank(byte[] stones, byte attacker, byte toPlay, int answer) throws IOException {
    TsumegoJudge.Problem p = problem(stones, attacker);
    List<KataGoJudge.Query> queries = new ArrayList<>();
    for (String profile : RANKS) {
      queries.add(humanQuery(stones, toPlay, profile));
    }
    List<KataGoJudge.Answer> answers = engine.ask(queries);
    float[] strongest = answers.get(RANKS.length - 1).humanPolicy;
    if (strongest == null) {
      return NOT_RATED;
    }
    if (strongest[answer] < MIN_HUMAN_SHARE) {
      return UNNATURAL;
    }
    int rank = RANKS.length;
    for (int i = RANKS.length - 1; i >= 0; i--) {
      float[] human = answers.get(i).humanPolicy;
      int[] top = topMoves(p, human, 1);
      if (top.length == 0 || top[0] != answer) {
        break;
      }
      rank = i;
    }
    return rank;
  }

  /**
   * The answer's share of each HumanSL profile's first look at the diagram, in {@link #RANKS}
   * order; null without a human model. For measuring the rank label on real problems.
   */
  float[] humanShares(byte[] stones, byte toPlay, int answer) throws IOException {
    List<KataGoJudge.Query> queries = new ArrayList<>();
    for (String profile : RANKS) {
      queries.add(humanQuery(stones, toPlay, profile));
    }
    List<KataGoJudge.Answer> answers = engine.ask(queries);
    if (answers.get(RANKS.length - 1).humanPolicy == null) {
      return null;
    }
    float[] out = new float[RANKS.length];
    for (int i = 0; i < out.length; i++) {
      out[i] = answers.get(i).humanPolicy[answer];
    }
    return out;
  }

  /**
   * The instinctive first move of {@code toPlay}: the 5d player's one look at the diagram, or the
   * raw network's without a human model, as the hunt picks its traps; -1 when there is none.
   */
  int instinct(byte[] stones, byte attacker, byte toPlay) throws IOException {
    TsumegoJudge.Problem p = problem(stones, attacker);
    List<KataGoJudge.Answer> a =
        engine.ask(
            List.of(
                humanQuery(stones, toPlay, INSTINCT_PROFILE), TsumegoJudge.query(p, toPlay, 1)));
    float[] human = a.get(0).humanPolicy;
    int[] top = topMoves(p, human != null ? human : a.get(1).policy, 1);
    return top.length == 0 ? -1 : top[0];
  }

  /** The human player whose first instinct a problem must beat (with a human model). */
  static final String INSTINCT_PROFILE = "rank_5d";

  /**
   * The human network's view of the problem as a diagram: its stones alone on an empty board with
   * ordinary komi. On the framed board (stones everywhere) the amateur profiles are nearly flat
   * (they barely change from 10k to 9d); on the diagram they sharpen with rank as players do.
   */
  static KataGoJudge.Query humanQuery(byte[] stones, byte toPlay, String profile) {
    return new KataGoJudge.Query(stones, SIZE, SIZE, 7.5, toPlay, 1).asHuman(profile);
  }

  /** Wrong first moves shown with their refutation at most, the instinctive one included. */
  static final int MAX_WRONG_LINES = 3;

  /** Policy share from which a wrong first move is tempting enough to show its refutation. */
  static final float TEMPTING = 0.05f;

  /** The tried moves other than the answer and the instinct that tempt, most tempting first. */
  static List<Integer> tempting(Tried t, int answer, int instinct) {
    List<Integer> order = new ArrayList<>();
    for (int i = 0; i < t.moves.length; i++) {
      if (t.moves[i] != answer && t.moves[i] != instinct && t.prior[i] >= TEMPTING) {
        order.add(i);
      }
    }
    order.sort((a, b) -> Float.compare(t.prior[b], t.prior[a]));
    List<Integer> out = new ArrayList<>();
    for (int i : order) {
      out.add(t.moves[i]);
    }
    return out;
  }

  /** Stones taken away at most when trimming a problem. */
  static final int MAX_TRIMS = 10;

  /** Removals searched at most when trimming a problem. */
  static final int MAX_TRIM_TRIES = 24;

  /**
   * Stones a problem keeps at least when trimming takes away stones that are not stray: the 10th
   * percentile of XIAO's 101weiqi samples with room 18 or more (median 17). Trimmed down to the
   * bone, a hunted problem came out as 3 stones against 6 in an open corner, smaller than any big
   * real problem.
   */
  static final int MIN_STONES = 12;

  /**
   * The problem with the stones it does without taken away, farthest from the answer first: each
   * removal must leave the defender shut in and the answer the only move that works. Composers draw
   * no stone that does not matter; mined shapes carry stray stones from the game they came from.
   * Strays always go; other stones only while the problem keeps {@link #MIN_STONES}, and never in a
   * changed sample ({@code keepShape}): its stones are a real problem's shape, which trimming down
   * to the minimum only shrank (on the CPU both remixed near misses lost a third of their stones).
   */
  private byte[] trimmed(
      byte[] stones, byte attacker, boolean kill, int answer, List<String> edits, boolean keepShape)
      throws IOException {
    byte defender = (byte) (3 - attacker);
    byte toPlay = kill ? attacker : defender;
    List<Integer> order = new ArrayList<>();
    for (int q = 0; q < stones.length; q++) {
      if (stones[q] != TsumegoPosition.EMPTY) {
        order.add(q);
      }
    }
    // Stray stones (linked to none of their colour) first, then the farthest from the answer.
    byte[] before = stones;
    order.sort(
        (a, b) -> {
          boolean strayA = !ShapeMiner.linked(before, a);
          boolean strayB = !ShapeMiner.linked(before, b);
          if (strayA != strayB) {
            return strayA ? -1 : 1;
          }
          return Integer.compare(distance(b, answer), distance(a, answer));
        });
    int tries = 0;
    int removed = 0;
    for (int q : order) {
      if (tries >= MAX_TRIM_TRIES || removed >= MAX_TRIMS) {
        break;
      }
      if (ShapeMiner.linked(stones, q)
          && (keepShape
              || stones.length - ShapeMiner.count(stones, TsumegoPosition.EMPTY, null)
                  <= MIN_STONES)) {
        continue;
      }
      byte[] e = stones.clone();
      e[q] = TsumegoPosition.EMPTY;
      if (ShapeMiner.count(e, defender, null) < 3
          || !enclosed(e, defender)
          || !ShapeMiner.compact(e, defender)) {
        continue;
      }
      tries++;
      if (!unsettled(e, attacker, TsumegoJudge.MARGIN)) {
        continue;
      }
      Tried t = tryMoves(e, attacker, toPlay, answer);
      int a = t.indexOf(answer);
      if (a >= 0
          && works(kill, t.life[a])
          && secondAnswers(e, attacker, kill, answer, t, settings.visits).isEmpty()) {
        stones = e;
        removed++;
        edits.add("-@" + q);
      }
    }
    return stones;
  }

  /**
   * The candidates searched again with {@link #CONFIRM_FACTOR} times the visits, or null when the
   * shape is no longer unsettled, the answer stops working, the instinct stops failing, another
   * move is not clearly refuted or the answer fails with the frame {@link #WIDE_MARGIN} lines away
   * (a gap in the drawn wall: XIAO's problem 5 of the third GPU run lived that way). Records how
   * the answer works ({@link #koLevel}).
   */
  private Tried confirmed(
      byte[] stones, byte attacker, boolean kill, int answer, int instinct, Stats stats)
      throws IOException {
    int visits = settings.visits * CONFIRM_FACTOR;
    if (!unsettled(stones, attacker, TsumegoJudge.MARGIN, visits)) {
      return null;
    }
    byte toPlay = kill ? attacker : (byte) (3 - attacker);
    Tried t = tryMoves(stones, attacker, toPlay, answer, visits, instinct);
    int a = t.indexOf(answer);
    if (a < 0
        || !works(kill, t.life[a])
        || !secondAnswers(stones, attacker, kill, answer, t, visits).isEmpty()) {
      return null;
    }
    TsumegoJudge.Problem wide =
        TsumegoJudge.Problem.strict(stones, SIZE, SIZE, attacker, WIDE_MARGIN, kill, 0);
    if (!works(kill, answerAfter(wide, toPlay, answer, visits))) {
      stats.add(s -> s.notAsDrawn++);
      return null;
    }
    t.koLevel = koLevel(stones, attacker, kill, answer, visits);
    return t;
  }

  private double answerAfter(TsumegoJudge.Problem p, byte toPlay, int answer, int visits)
      throws IOException {
    return judge.statusAfter(p, toPlay, new int[] {answer}, visits).get(0).life;
  }

  /**
   * The fewest ko threats for the side the goal is reached against, with the frame {@link
   * #WIDE_MARGIN} lines away, that make the answer fail: 1 for a ko, 2 or 3 for an approach ko that
   * side is one or two moves short of; 0 when it holds against {@link TsumegoFrame#THREATS}
   * threats, a clean result. The most threats are tried first, so a search that misreads a frame
   * with fewer cannot call a clean answer a ko. XIAO (2026-12-17): kos and approach kos are fine,
   * labelled.
   */
  int koLevel(byte[] stones, byte attacker, boolean kill, int answer, int visits)
      throws IOException {
    byte toPlay = kill ? attacker : (byte) (3 - attacker);
    int most = 0;
    for (int threats = TsumegoFrame.THREATS; threats > 0 && most == 0; threats--) {
      if (strictProblem(stones, attacker, kill, threats).framed().threatBlocks.length == threats) {
        most = threats;
      }
    }
    if (most == 0
        || works(
            kill,
            answerAfter(strictProblem(stones, attacker, kill, most), toPlay, answer, visits))) {
      return 0;
    }
    for (int threats = 1; threats < most; threats++) {
      if (!works(
          kill,
          answerAfter(strictProblem(stones, attacker, kill, threats), toPlay, answer, visits))) {
        return threats;
      }
    }
    return most;
  }

  private static TsumegoJudge.Problem strictProblem(
      byte[] stones, byte attacker, boolean kill, int threats) {
    return TsumegoJudge.Problem.strict(stones, SIZE, SIZE, attacker, WIDE_MARGIN, kill, threats);
  }

  private static final class Edit {
    final byte[] stones;
    final Tried tried;
    final String name;

    Edit(byte[] stones, Tried tried, String name) {
      this.stones = stones;
      this.tried = tried;
      this.name = name;
    }
  }

  /** Moves of each engine line compared when looking for where a second answer differs. */
  static final int LINE_LOOK = 8;

  /**
   * One stone added or removed so that the first other working move fails while the answer still
   * works and the shape stays shut in and unsettled; null when no tried edit does. As a composer
   * does, the edits first go where the other move's line needs a point that the answer's line does
   * not (a stone there, or an attacker stone next to it taken away), then anywhere next to the
   * other move. Random edits next to it alone made 2 of about 180 problems unique.
   */
  private Edit removeAlternative(
      byte[] stones, byte attacker, boolean kill, int answer, List<Integer> others)
      throws IOException {
    int other = others.get(0);
    byte defender = (byte) (3 - attacker);
    byte toPlay = kill ? attacker : defender;
    // Killing: help the defender, or take an attacker stone away. Living: the reverse.
    byte adds = kill ? defender : attacker;
    byte removes = kill ? attacker : defender;
    List<TsumegoJudge.Status> lines =
        judge.statusAfter(
            problem(stones, attacker), toPlay, new int[] {other, answer}, settings.visits);
    Set<Integer> answerLine = new LinkedHashSet<>(pv(lines.get(1), answer));
    Set<Integer> guided = new LinkedHashSet<>();
    for (int q : pv(lines.get(0), other)) {
      if (q == other || answerLine.contains(q)) {
        continue;
      }
      guided.add(q);
      for (int n : ShapeMiner.neighbours(q)) {
        if (stones[n] == removes && !answerLine.contains(n)) {
          guided.add(n);
        }
      }
    }
    List<Integer> near = new ArrayList<>();
    for (int q = 0; q < stones.length; q++) {
      // The other move's own point stays open: it must fail, not vanish.
      int reach = stones[q] == TsumegoPosition.EMPTY ? 1 : 2;
      if (q != answer && q != other && distance(q, other) <= reach && !guided.contains(q)) {
        near.add(q);
      }
    }
    Collections.shuffle(near, random);
    List<Integer> points = new ArrayList<>(guided);
    points.remove(Integer.valueOf(answer));
    points.addAll(near);
    int triedEdits = 0;
    for (int q : points) {
      if (triedEdits >= settings.editsPerRound) {
        break;
      }
      byte[] e = stones.clone();
      String name;
      if (stones[q] == TsumegoPosition.EMPTY) {
        ShapeMiner.place(e, q, adds);
        if (e[q] != adds) {
          continue;
        }
        name = "+" + (adds == TsumegoPosition.BLACK ? "B" : "W") + "@" + q;
      } else if (stones[q] == removes) {
        e[q] = TsumegoPosition.EMPTY;
        name = "-@" + q;
      } else {
        continue;
      }
      if (e[answer] != TsumegoPosition.EMPTY || !enclosed(e, defender)) {
        continue;
      }
      triedEdits++;
      if (!unsettled(e, attacker, TsumegoJudge.MARGIN)) {
        continue;
      }
      Tried t = tryMoves(e, attacker, toPlay, answer);
      int a = t.indexOf(answer);
      if (a < 0 || !works(kill, t.life[a])) {
        continue;
      }
      if (secondAnswers(e, attacker, kill, answer, t, settings.visits).size() < others.size()) {
        return new Edit(e, t, name);
      }
    }
    return null;
  }

  /** The first {@link #LINE_LOOK} points of a searched first move's line, the move itself first. */
  static List<Integer> pv(TsumegoJudge.Status s, int first) {
    List<Integer> out = new ArrayList<>(List.of(first));
    if (!s.answer.moves.isEmpty()) {
      int[] pv = s.answer.moves.get(0).pv;
      for (int i = 1; i < pv.length && i < LINE_LOOK; i++) {
        if (pv[i] >= 0) {
          out.add(pv[i]);
        }
      }
    }
    return out;
  }

  /**
   * Whether the defender is visibly shut in, as a problem book draws it: it cannot reach the
   * attacker's outermost line or the far side of the quarter board without crossing an attacker
   * stone or a closed gap (an empty point next to two attacker stones, or next to one on the first
   * line). The problem file carries no frame, so a defender that could walk out is no problem.
   */
  static boolean enclosed(byte[] stones, byte defender) {
    return ShapeMiner.shutIn(stones, defender) != null
        && TsumegoCreator.contained(stones, defender);
  }

  /**
   * Receives the problems dropped only for a main line shorter than {@link #MIN_MAIN_LINE}, so a
   * run can show whether that rule throws good problems away (it was the biggest filter on the
   * first GPU run: 24 of 26 confirmed problems). Called from the checking threads.
   */
  public void onNearMiss(Consumer<Found> receiver) {
    nearMisses = receiver;
  }

  /**
   * Receives each position's furthest level ({@link SeedPool}) with the shape it got there with,
   * once per position given to {@link #hunt}, repeats of earlier ones aside.
   */
  void onReached(Reached receiver) {
    reached = receiver;
  }

  /** Who moves first decides, with the frame {@code margin} empty lines beyond the stones. */
  boolean unsettled(byte[] stones, byte attacker, int margin) throws IOException {
    return unsettled(stones, attacker, margin, settings.visits);
  }

  boolean unsettled(byte[] stones, byte attacker, int margin, int visits) throws IOException {
    byte defender = (byte) (3 - attacker);
    TsumegoJudge.Problem problem = new TsumegoJudge.Problem(stones, SIZE, SIZE, attacker, margin);
    List<TsumegoJudge.Problem> p = List.of(problem);
    double[] life = {judge.status(p, attacker, visits).get(0).life, 0};
    if (life[0] > CLEAR) {
      return false;
    }
    life[1] = judge.status(p, defender, visits).get(0).life;
    List<TsumegoJudge.Problem> sides = List.of(problem, problem);
    DeeperSearch.settle(
        engine,
        sides,
        i -> v -> TsumegoJudge.query(problem, side(problem, i), v),
        life,
        visits,
        deepestVisits(),
        i -> DeeperSearch.pairOpen(life, i));
    return life[0] < -CLEAR && life[1] > CLEAR;
  }

  /** The side to move in search {@code i} of a pair: even the attacker, odd the defender. */
  private static byte side(TsumegoJudge.Problem p, int i) {
    return i % 2 == 0 ? p.attacker : p.defender();
  }

  /** The most visits a search left open gets ({@link DeeperSearch}). */
  private int deepestVisits() {
    return settings.visits * DeeperSearch.FACTORS[DeeperSearch.FACTORS.length - 1];
  }

  /**
   * The most visits a search left open gets while screening a whole batch (who moves first decides,
   * the instincts): only the first step. On 61 open real samples (CPU b10) the 4x step settled 18
   * and the 16x step 5 more for four times the visits, ten times the cost per position kept, and
   * most positions kept there fall out later; a trap's own checks still read to {@link
   * #deepestVisits}.
   */
  private int screenVisits() {
    return settings.visits * DeeperSearch.FACTORS[0];
  }

  /**
   * Whether {@code answer} is the answer of the sample a position was made from too: the sample
   * needs a move for the goal (unsettled) and this one achieves it. Such a find is the sample's own
   * problem with a few stones changed, not a new one.
   */
  boolean solvesOrigin(byte[] origin, byte attacker, boolean kill, int answer) throws IOException {
    if (origin[answer] != TsumegoPosition.EMPTY
        || !unsettled(origin, attacker, TsumegoJudge.MARGIN)) {
      return false;
    }
    byte toPlay = kill ? attacker : (byte) (3 - attacker);
    TsumegoJudge.Problem p = problem(origin, attacker);
    return works(
        kill, judge.statusAfter(p, toPlay, new int[] {answer}, settings.visits).get(0).life);
  }

  /** Candidate first moves and the defender's life after each, searched. */
  static final class Tried {
    int[] moves;
    double[] life;
    float[] prior;

    /** Set by {@link #confirmed}: see {@link Found#koLevel}. */
    int koLevel;

    int indexOf(int move) {
      for (int i = 0; i < moves.length; i++) {
        if (moves[i] == move) {
          return i;
        }
      }
      return -1;
    }
  }

  /** The network's top candidates, the search's choice and {@code extra}, each searched. */
  Tried tryMoves(byte[] stones, byte attacker, byte toPlay, int extra) throws IOException {
    return tryMoves(stones, attacker, toPlay, extra, settings.visits, -1);
  }

  private Tried tryMoves(
      byte[] stones, byte attacker, byte toPlay, int extra, int visits, int alsoTry)
      throws IOException {
    TsumegoJudge.Problem p = problem(stones, attacker);
    TsumegoJudge.Status root = judge.status(List.of(p), toPlay, visits).get(0);
    Set<Integer> set = new LinkedHashSet<>();
    for (int move : topMoves(p, root.answer.policy, settings.candidates)) {
      set.add(move);
    }
    if (root.bestMove() >= 0) {
      set.add(root.bestMove());
    }
    if (extra >= 0 && stones[extra] == TsumegoPosition.EMPTY) {
      set.add(extra);
    }
    if (alsoTry >= 0 && stones[alsoTry] == TsumegoPosition.EMPTY) {
      set.add(alsoTry);
    }
    int[] moves = set.stream().mapToInt(Integer::intValue).toArray();
    List<TsumegoJudge.Status> after = judge.statusAfter(p, toPlay, moves, visits);
    Tried t = new Tried();
    t.moves = moves;
    t.life = new double[moves.length];
    t.prior = new float[moves.length];
    for (int i = 0; i < moves.length; i++) {
      t.life[i] = after.get(i).life;
      t.prior[i] = root.answer.policy == null ? 0 : root.answer.policy[moves[i]];
    }
    settle(t, p, toPlay == p.attacker, toPlay, visits);
    return t;
  }

  /**
   * Searches the moves a search left unclear (neither working nor clearly failing) again with
   * {@code visits}: at 100 visits a third of the traps with one working move also had candidates
   * between dead and alive, which counted as second answers.
   */
  private void settle(Tried t, TsumegoJudge.Problem p, boolean kill, byte toPlay, int visits)
      throws IOException {
    List<TsumegoJudge.Problem> problems = Collections.nCopies(t.moves.length, p);
    DeeperSearch.settle(
        engine,
        problems,
        i -> v -> TsumegoJudge.query(p, toPlay, v).onlyFirstMoves(t.moves[i]),
        t.life,
        visits,
        Math.max(deepestVisits(), visits * CONFIRM_FACTOR),
        i -> !works(kill, t.life[i]) && !fails(kill, t.life[i]));
  }

  /**
   * The second answers ({@link #others}) that still work when the side the goal is reached against
   * has ko threats, while the answer holds against them: a move that only wins a ko where the
   * answer wins outright is a wrong answer in a problem book, not a second one. KataGo counted a
   * second working first move in 32 of 79 of XIAO's real 5D-7D problems with a clear goal.
   */
  List<Integer> secondAnswers(
      byte[] stones, byte attacker, boolean kill, int answer, Tried t, int visits)
      throws IOException {
    List<Integer> others = others(t, answer, kill);
    if (others.isEmpty()) {
      return others;
    }
    TsumegoJudge.Problem strict =
        TsumegoJudge.Problem.strict(stones, SIZE, SIZE, attacker, TsumegoJudge.MARGIN, kill);
    int[] moves = new int[others.size() + 1];
    moves[0] = answer;
    for (int i = 0; i < others.size(); i++) {
      moves[i + 1] = others.get(i);
    }
    byte toPlay = kill ? attacker : (byte) (3 - attacker);
    List<TsumegoJudge.Status> after = judge.statusAfter(strict, toPlay, moves, visits);
    if (!works(kill, after.get(0).life)) {
      return others;
    }
    List<Integer> out = new ArrayList<>();
    for (int i = 0; i < others.size(); i++) {
      if (!fails(kill, after.get(i + 1).life)) {
        out.add(others.get(i));
      }
    }
    return out;
  }

  /** The moves other than the answer that work or are not clearly refuted. */
  static List<Integer> others(Tried t, int answer, boolean kill) {
    List<Integer> out = new ArrayList<>();
    for (int i = 0; i < t.moves.length; i++) {
      if (t.moves[i] != answer && !fails(kill, t.life[i])) {
        out.add(t.moves[i]);
      }
    }
    return out;
  }

  /**
   * Moves of the instinct's refutation line that must be played before the network's raw intuition
   * (no search) sees that the instinct fails: a trap whose refutation shows at once is a one-look
   * problem; one that still looks right after the refuting reply has to be read out.
   */
  static final int MIN_DECEPTION = 2;

  /**
   * How many moves of {@code line} (the wrong first move and its refutation) are played before the
   * raw network sees that the first move fails; {@code line.length + 1} when it never does.
   */
  int seenThrough(byte[] stones, byte attacker, boolean kill, int[] line) throws IOException {
    TsumegoJudge.Problem p = problem(stones, attacker);
    byte toPlay = kill ? attacker : (byte) (3 - attacker);
    List<KataGoJudge.Query> queries = new ArrayList<>();
    for (int k = 1; k <= line.length; k++) {
      queries.add(TsumegoJudge.query(p, toPlay, 1).after(Arrays.copyOf(line, k)));
    }
    List<KataGoJudge.Answer> answers = engine.ask(queries);
    for (int k = 0; k < answers.size(); k++) {
      if (fails(kill, TsumegoJudge.life(p, answers.get(k)))) {
        return k + 1;
      }
    }
    return line.length + 1;
  }

  /**
   * How many moves of the answer's {@code line} are played before the raw network sees that the
   * answer works: how far a solver must read once the first move is found. {@code line.length + 1}
   * when it never does.
   */
  int readingDepth(byte[] stones, byte attacker, boolean kill, int[] line) throws IOException {
    TsumegoJudge.Problem p = problem(stones, attacker);
    byte toPlay = kill ? attacker : (byte) (3 - attacker);
    List<KataGoJudge.Query> queries = new ArrayList<>();
    for (int k = 1; k <= line.length; k++) {
      queries.add(TsumegoJudge.query(p, toPlay, 1).after(Arrays.copyOf(line, k)));
    }
    List<KataGoJudge.Answer> answers = engine.ask(queries);
    for (int k = 0; k < answers.size(); k++) {
      if (works(kill, TsumegoJudge.life(p, answers.get(k)))) {
        return k + 1;
      }
    }
    return line.length + 1;
  }

  /** Moves of a main line at most. */
  static final int MAX_LINE = 12;

  /**
   * The answer's main line of key moves, one search per move: the other side plays its best
   * resistance inside the problem, the solver the one move that keeps the result. A problem has one
   * answer at every step of its main line, not only the first (XIAO), so the line ends before a
   * reply that leaves no single key move: one the solver could ignore, or one that several moves
   * (or a move the engine cannot settle) answer; there the reading is over. Null when no move keeps
   * the result after some reply: the answer is refuted later in its own line.
   */
  int[] mainLine(byte[] stones, byte attacker, boolean kill, int answer, int visits)
      throws IOException {
    return mainLine(stones, attacker, kill, answer, visits, new LineEnd());
  }

  /** Why a main line ended where it did: for the near-miss note and for {@link #deepen}. */
  static final class LineEnd {
    /** The line ended because it reached {@link #MAX_LINE} moves. */
    static final String LENGTH = "the longest line";

    /** The answer settled the problem: the other side's reply needs no answer. */
    static final String OVER = "nothing to answer";

    /** Several moves keep the result after a reply: the solver has a choice there. */
    static final String CHOICE = "two answers";

    /** A move after a reply the engine could not settle either way. */
    static final String UNCLEAR = "unclear";

    /** The other side's best reply is outside the problem, or there is no room left. */
    static final String LEFT = "reply outside";

    String reason = LENGTH;

    /** The line up to the solver's turn where it ended: the main line and the reply. */
    int[] at = new int[0];

    /** With {@link #CHOICE}: the moves that work there, the engine's least likely first. */
    int[] choice = new int[0];

    /**
     * Indexes in the line of the solver's key moves, the only move that works at their step; the
     * first move is one. The line goes on through steps with a choice (another order, a second way
     * to the same result): in real problems those are harmless.
     */
    List<Integer> keys = new ArrayList<>(List.of(0));

    /** The first step where the solver had a choice: its line so far and the moves that work. */
    int[] choiceAt = new int[0];

    int[] firstChoice = new int[0];

    String describe(int moves) {
      return reason.equals(LENGTH) ? reason : reason + " after move " + moves;
    }
  }

  int[] mainLine(byte[] stones, byte attacker, boolean kill, int answer, int visits, LineEnd end)
      throws IOException {
    return mainLines.mainLine(stones, attacker, kill, answer, visits, end);
  }

  /** A problem whose main line grew by {@link #deepen}. */
  static final class Deepened {
    final byte[] stones;
    final int[] main;
    final LineEnd end;
    final List<String> names;

    Deepened(byte[] stones, int[] main, LineEnd end, List<String> names) {
      this.stones = stones;
      this.main = main;
      this.end = end;
      this.names = names;
    }
  }

  /**
   * XIAO's own method (change the shape until the tesuji is the only answer) at the step where the
   * main line ended too soon: because the solver could choose between moves there, or because the
   * answer settled everything and the reply needed no answer. Each edit adds a stone for the other
   * side or takes one of the solver's away, where the line ended, so that one choice fails or the
   * reply becomes a threat. An edit is kept when the shape stays shut in and unsettled, the answer
   * still works and is still the only first move, and the main line grows; edits go on until the
   * line is long enough or none helps. Null when no edit made the line longer. On the GPU runs the
   * short line stopped nearly every confirmed problem (24 of 26, then 11 of 12, then 5 of 5).
   */
  Deepened deepen(byte[] stones, byte attacker, boolean kill, int answer, int[] main, LineEnd end)
      throws IOException {
    return mainLines.deepen(stones, attacker, kill, answer, main, end);
  }

  /** The problem's area ({@code region}) as the board now stands. */
  static byte[] current(byte[] region, byte[] board) {
    byte[] now = region.clone();
    for (int q = 0; q < now.length; q++) {
      if (now[q] != TsumegoFrame.OUTSIDE) {
        now[q] = board[q];
      }
    }
    return now;
  }

  static int[] empties(byte[] area) {
    List<Integer> out = new ArrayList<>();
    for (int q = 0; q < area.length; q++) {
      if (area[q] == TsumegoPosition.EMPTY) {
        out.add(q);
      }
    }
    return ints(out);
  }

  static int[] ints(List<Integer> line, int... more) {
    int[] out = new int[line.size() + more.length];
    for (int i = 0; i < line.size(); i++) {
      out[i] = line.get(i);
    }
    System.arraycopy(more, 0, out, line.size(), more.length);
    return out;
  }

  /** The engine's line after {@code first}, kept while it stays near the problem. */
  int[] line(byte[] stones, byte attacker, byte toPlay, int first) throws IOException {
    TsumegoJudge.Problem p = problem(stones, attacker);
    TsumegoJudge.Status s = judge.statusAfter(p, toPlay, new int[] {first}, settings.visits).get(0);
    int[] pv = s.answer.moves.isEmpty() ? new int[] {first} : s.answer.moves.get(0).pv;
    int[] box = box(stones);
    int n = 0;
    while (n < pv.length && n < 12 && pv[n] >= 0 && near(box, pv[n])) {
      n++;
    }
    int[] out = new int[Math.max(1, n)];
    out[0] = first;
    System.arraycopy(pv, 0, out, 0, n);
    return out;
  }

  static boolean works(boolean kill, double life) {
    return kill ? life < -CLEAR : life > CLEAR;
  }

  static boolean fails(boolean kill, double life) {
    return kill ? life > FAILS : life < -FAILS;
  }

  static TsumegoJudge.Problem problem(byte[] stones, byte attacker) {
    return new TsumegoJudge.Problem(stones, SIZE, SIZE, attacker);
  }

  /** The {@code n} empty points of the problem's area with the highest policy. */
  static int[] topMoves(TsumegoJudge.Problem p, float[] policy, int n) {
    return topMoves(p.region(), policy, n);
  }

  static int[] topMoves(byte[] region, float[] policy, int n) {
    List<Integer> points = new ArrayList<>();
    for (int i = 0; i < region.length; i++) {
      if (region[i] == TsumegoPosition.EMPTY && policy != null && policy[i] > 0) {
        points.add(i);
      }
    }
    points.sort((a, b) -> Float.compare(policy[b], policy[a]));
    int[] out = new int[Math.min(n, points.size())];
    for (int i = 0; i < out.length; i++) {
      out[i] = points.get(i);
    }
    return out;
  }

  static int distance(int a, int b) {
    return Math.max(Math.abs(a % SIZE - b % SIZE), Math.abs(a / SIZE - b / SIZE));
  }

  /** minX, minY, maxX, maxY of the stones. */
  static int[] box(byte[] stones) {
    int[] b = {SIZE, SIZE, -1, -1};
    for (int p = 0; p < stones.length; p++) {
      if (stones[p] != TsumegoPosition.EMPTY) {
        b[0] = Math.min(b[0], p % SIZE);
        b[1] = Math.min(b[1], p / SIZE);
        b[2] = Math.max(b[2], p % SIZE);
        b[3] = Math.max(b[3], p / SIZE);
      }
    }
    return b;
  }

  static boolean near(int[] box, int p) {
    int x = p % SIZE;
    int y = p / SIZE;
    return x >= box[0] - 1 && x <= box[2] + 1 && y >= box[1] - 1 && y <= box[3] + 1;
  }
}
