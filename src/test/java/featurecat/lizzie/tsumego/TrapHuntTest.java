package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.IntUnaryOperator;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class TrapHuntTest {
  private static final int N = 19;
  private static final int INSTINCT = 0; // (0, 0)
  private static final int ANSWER = 2 * N + 2; // (2, 2)
  private static final int OTHER = N; // (0, 1)

  /**
   * A scripted engine. Attacker Black, defender White. {@code lifeAfter} gives White's life after a
   * restricted first move (index of the move); unrestricted searches give dead with Black to play
   * and alive with White to play.
   */
  private static final class Script implements KataGoJudge.Link {
    final Deque<String> replies = new ConcurrentLinkedDeque<>();
    IntUnaryOperator lifeAfterPercent;

    /** With this many visits or more, White's life after the answer (a refutation found deeper). */
    int deepVisits = Integer.MAX_VALUE;

    int deepAnswerPercent;

    /** With deepVisits or more, White's life after a first move other than the answer. */
    IntUnaryOperator deepLifeAfterPercent;

    /**
     * Index in TrapHunt.RANKS from which the human network plays the answer; -1: no human model.
     */
    int humanFindsFrom = -1;

    /** The engine's line after its first move: four more moves near the shape by default. */
    String[] pvTail = {"C17", "D18", "A17", "D17"};

    /** As humanFindsFrom, for the key moves after the first (with the line so far played). */
    int humanFindsLaterFrom = TrapHunt.rankIndex("rank_7d");

    /** The 9d's share of the answer when humanFindsFrom is set (the top move gets 0.6). */
    double answerShare9d = 0.6;

    /**
     * The main line, move by move, for queries that play moves first: the side to move plays the
     * next move of it, and with Black to move only that move kills.
     */
    String[] mainLine = {"C17", "B19", "A18", "A17", "C19"};

    /** Moves of the line after which Black could pass and White would still die. */
    int settledAfter = Integer.MAX_VALUE;

    /** Moves of the line after which {@link #secondAnswer} kills too. */
    int secondAnswerAt = -1;

    int secondAnswer = INSTINCT;

    /** Moves of the line after which no black move kills. */
    int refutedAt = -1;

    /** The engine's line after OTHER, when it differs from the answer's. */
    String[] otherPvTail;

    /** A point where a white stone makes OTHER fail. */
    int otherFailsWithWhiteAt = -1;

    /** A point where the answer needs a black stone: without it the answer fails. */
    int answerNeedsBlackAt = -1;

    /** Moves of the instinct's line after which the raw network (1 visit) sees that it fails. */
    int rawSeesRefutationAfter = 3;

    /** Moves of the answer's line after which the raw network sees that it kills; 0: Script's. */
    int rawSeesKillAfter;

    int queries;

    /** Searches restricted to given first moves so far (the trap and answer checks). */
    int restricted;

    /** Unrestricted searches see White alive whoever moves first. */
    boolean settledAlive;

    @Override
    public void send(String line) {
      queries++;
      JSONObject q = new JSONObject(line);
      boolean blackToPlay = q.getString("initialPlayer").equals("B");
      double whiteLife;
      int first = -1;
      JSONArray allow = q.optJSONArray("allowMoves");
      if (allow != null) {
        restricted++;
      }
      JSONArray played = q.getJSONArray("moves");
      int k = played.length();
      boolean passed = k > 0 && played.getJSONArray(k - 1).getString(1).equals("pass");
      if (passed) {
        k--;
      }
      if (played.length() > 0) {
        blackToPlay = played.getJSONArray(played.length() - 1).getString(0).equals("W");
      }
      if (passed) {
        whiteLife = k >= settledAfter ? -0.9 : 0.9;
      } else if (k > 0
          && allow != null
          && allow.getJSONObject(0).getJSONArray("moves").length() == 1) {
        first = KataGoJudge.point(allow.getJSONObject(0).getJSONArray("moves").getString(0), N, N);
        boolean kills =
            k != refutedAt
                && ((k < mainLine.length && first == KataGoJudge.point(mainLine[k], N, N))
                    || (k == secondAnswerAt && first == secondAnswer));
        whiteLife = kills ? -0.9 : 0.9;
      } else if (k > 0
          && q.getInt("maxVisits") == 1
          && played.getJSONArray(0).getString(1).equals(KataGoJudge.coordinate(0, 0, N))) {
        // Raw view along the instinct's (A19's) refutation.
        whiteLife = k >= rawSeesRefutationAfter ? 0.9 : -0.9;
      } else if (k > 0
          && rawSeesKillAfter > 0
          && q.getInt("maxVisits") == 1
          && played
              .getJSONArray(0)
              .getString(1)
              .equals(KataGoJudge.coordinate(ANSWER % N, ANSWER / N, N))) {
        whiteLife = k >= rawSeesKillAfter ? -0.9 : 0.9;
      } else if (k > 0) {
        whiteLife = blackToPlay ? -0.9 : 0.9;
        first = k < mainLine.length ? KataGoJudge.point(mainLine[k], N, N) : KataGoJudge.PASS;
      } else if (allow != null) {
        first = KataGoJudge.point(allow.getJSONObject(0).getJSONArray("moves").getString(0), N, N);
        whiteLife = lifeAfterPercent.applyAsInt(first) / 100.0;
        if (first == ANSWER && answerNeedsBlackAt >= 0) {
          String at = KataGoJudge.coordinate(answerNeedsBlackAt % N, answerNeedsBlackAt / N, N);
          boolean there = false;
          JSONArray stones = q.getJSONArray("initialStones");
          for (int i = 0; i < stones.length(); i++) {
            JSONArray stone = stones.getJSONArray(i);
            there |= stone.getString(0).equals("B") && stone.getString(1).equals(at);
          }
          if (!there) {
            whiteLife = 0.9;
          }
        }
        if (first == OTHER && otherFailsWithWhiteAt >= 0) {
          String at =
              KataGoJudge.coordinate(otherFailsWithWhiteAt % N, otherFailsWithWhiteAt / N, N);
          JSONArray stones = q.getJSONArray("initialStones");
          for (int i = 0; i < stones.length(); i++) {
            JSONArray stone = stones.getJSONArray(i);
            if (stone.getString(0).equals("W") && stone.getString(1).equals(at)) {
              whiteLife = 0.9;
            }
          }
        }
        if (first == ANSWER && q.getInt("maxVisits") >= deepVisits) {
          whiteLife = deepAnswerPercent / 100.0;
        } else if (deepLifeAfterPercent != null && q.getInt("maxVisits") >= deepVisits) {
          whiteLife = deepLifeAfterPercent.applyAsInt(first) / 100.0;
        }
      } else {
        whiteLife = blackToPlay && !settledAlive ? -0.9 : 0.9;
      }
      JSONArray own = new JSONArray();
      JSONArray policy = new JSONArray();
      for (int i = 0; i < N * N; i++) {
        own.put(-whiteLife);
        policy.put(i == INSTINCT ? 0.5 : i == OTHER ? 0.2 : i == ANSWER ? 0.05 : 0.001);
      }
      policy.put(0.0);
      JSONArray human = null;
      JSONObject settings = q.optJSONObject("overrideSettings");
      if (humanFindsFrom >= 0 && settings != null && settings.has("humanSLProfile")) {
        int rank = TrapHunt.rankIndex(settings.getString("humanSLProfile"));
        int top = rank >= humanFindsFrom ? ANSWER : INSTINCT;
        if (k > 0) {
          top = rank >= humanFindsLaterFrom ? KataGoJudge.point(mainLine[k], N, N) : INSTINCT;
        }
        human = new JSONArray();
        for (int i = 0; i < N * N; i++) {
          double share = i == top ? 0.6 : 0.001;
          if (i == ANSWER && rank == TrapHunt.RANKS.length - 1) {
            share = answerShare9d;
          }
          human.put(share);
        }
        human.put(0.0);
      }
      int best = first >= 0 || k > 0 ? first : ANSWER;
      String move =
          best == KataGoJudge.PASS ? "pass" : KataGoJudge.coordinate(best % N, best / N, N);
      JSONArray pv = new JSONArray().put(move);
      for (String m : best == OTHER && otherPvTail != null ? otherPvTail : pvTail) {
        pv.put(m);
      }
      replies.add(
          new JSONObject()
              .put("id", q.getString("id"))
              .put("ownership", own)
              .put("policy", policy)
              .putOpt("humanPolicy", human)
              .put(
                  "moveInfos",
                  new JSONArray()
                      .put(
                          new JSONObject()
                              .put("move", move)
                              .put("visits", 10)
                              .put("winrate", 0.5)
                              .put("pv", pv)))
              .toString());
    }

    @Override
    public String receive() {
      return replies.poll();
    }

    @Override
    public void close() {}
  }

  private static byte[] shape() {
    byte[] s = new byte[N * N];
    int[][] white = {{1, 1}, {2, 1}, {1, 2}};
    int[][] black = {{0, 3}, {1, 3}, {2, 3}, {3, 2}, {3, 1}, {3, 0}};
    for (int[] p : white) {
      s[p[1] * N + p[0]] = TsumegoPosition.WHITE;
    }
    for (int[] p : black) {
      s[p[1] * N + p[0]] = TsumegoPosition.BLACK;
    }
    return s;
  }

  private static TrapHunt hunt(Script script) {
    return new TrapHunt(
        new KataGoJudge(script), new TrapHunt.Settings(10, 3, 2, 4, 2), new Random(1));
  }

  @Test
  void keepsAProblemWhoseInstinctiveMoveFailsAndWhoseHiddenAnswerStandsAlone() throws IOException {
    Script script = new Script();
    // After the instinctive move or the other candidate White lives; after the answer it dies.
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    TrapHunt.Found f = found.get(0);
    assertTrue(f.kill);
    assertEquals(TsumegoPosition.BLACK, f.toPlay);
    assertEquals(ANSWER, f.answer);
    assertEquals(INSTINCT, f.instinct);
    assertEquals(ANSWER, f.mainLine[0]);
    assertEquals(5, f.mainLine.length);
    assertEquals(2, f.wrongLines.size());
    assertEquals(INSTINCT, f.wrongLines.get(0)[0]);
    assertEquals(OTHER, f.wrongLines.get(1)[0], "the other tempting move is refuted too");
    assertEquals(1, stats.traps);
    assertEquals(1, stats.unsettled);
    assertEquals(1, stats.unique);
    assertEquals(1, stats.confirmed);
    assertEquals(TrapHunt.NOT_RATED, f.humanRank, "the engine has no human model");
    // Nine linked stones are already fewer than a trimmed problem keeps: nothing is taken away.
    assertTrue(f.edits.isEmpty(), f.edits.toString());
    assertEquals(3, ShapeMiner.count(f.stones, TsumegoPosition.WHITE, null));
  }

  @Test
  void aChangedSampleWhoseAnswerAlsoSolvesTheSampleIsTheSamplesOwnProblem() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    byte[] sample = shape();
    sample[3 * N + 3] = TsumegoPosition.BLACK;
    List<TrapHunt.Found> found =
        hunt(script)
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK, sample)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.confirmed);
    assertEquals(1, stats.copies);
  }

  @Test
  void aChangedSampleWithANewAnswerIsAProblemOfItsOwn() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // The answer needs a black stone the sample lacked: the change made it work.
    script.answerNeedsBlackAt = 3 * N;
    byte[] sample = shape();
    sample[3 * N] = TsumegoPosition.EMPTY;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script)
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK, sample)), stats);
    assertEquals(1, found.size());
    assertEquals(0, stats.copies);
    assertTrue(found.get(0).fromSample);
    TrapHunt.Found mined =
        hunt(script)
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats)
            .get(0);
    assertFalse(mined.fromSample);
  }

  @Test
  void trimmingStopsWhileTheProblemIsStillAsBigAsARealOne() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    byte[] shape = shape();
    // A second black wall behind the first: the script's verdicts ignore the stones, so each of
    // these could go, but the trimmer stops at TrapHunt.MIN_STONES.
    int[][] outer = {{0, 4}, {1, 4}, {2, 4}, {3, 3}, {4, 2}, {4, 1}, {4, 0}};
    for (int[] p : outer) {
      shape[p[1] * N + p[0]] = TsumegoPosition.BLACK;
    }
    List<TrapHunt.Found> found =
        hunt(script)
            .hunt(
                List.of(new ShapeMiner.Position(shape, TsumegoPosition.BLACK)),
                new TrapHunt.Stats());
    assertEquals(1, found.size());
    TrapHunt.Found f = found.get(0);
    assertEquals(16 - TrapHunt.MIN_STONES, f.edits.size(), f.edits.toString());
    assertEquals(
        TrapHunt.MIN_STONES,
        f.stones.length - ShapeMiner.count(f.stones, TsumegoPosition.EMPTY, null));
    assertTrue(ShapeMiner.shutIn(f.stones, TsumegoPosition.WHITE) != null);
    assertEquals(3, ShapeMiner.count(f.stones, TsumegoPosition.WHITE, null));
  }

  @Test
  void aChangedSampleKeepsItsShapeAndLosesOnlyItsStrays() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    byte[] shape = shape();
    int[][] outer = {{0, 4}, {1, 4}, {2, 4}, {3, 3}, {4, 2}, {4, 1}, {4, 0}};
    for (int[] p : outer) {
      shape[p[1] * N + p[0]] = TsumegoPosition.BLACK;
    }
    shape[8 * N + 8] = TsumegoPosition.BLACK;
    // The answer needs a black stone the sample lacked: the change made it work.
    byte[] sample = shape.clone();
    sample[3 * N] = TsumegoPosition.EMPTY;
    script.answerNeedsBlackAt = 3 * N;
    List<TrapHunt.Found> found =
        hunt(script)
            .hunt(
                List.of(new ShapeMiner.Position(shape, TsumegoPosition.BLACK, sample)),
                new TrapHunt.Stats());
    assertEquals(1, found.size());
    TrapHunt.Found f = found.get(0);
    assertEquals(List.of("-@" + (8 * N + 8)), f.edits, "only the stray goes");
    assertEquals(16, f.stones.length - ShapeMiner.count(f.stones, TsumegoPosition.EMPTY, null));
  }

  @Test
  void aMoveTheShortSearchCannotSettleIsSearchedDeeperBeforeItCountsAsASecondAnswer()
      throws IOException {
    Script script = new Script();
    // At 10 visits OTHER leaves White between dead and alive; at 40 White clearly lives.
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : m == OTHER ? 0 : 90;
    script.deepVisits = 10 * TrapHunt.CONFIRM_FACTOR;
    script.deepAnswerPercent = -90;
    script.deepLifeAfterPercent = m -> 90;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    assertEquals(1, stats.unique);
  }

  @Test
  void aSecondAnswerIsEditedAwayWhereItsLineDiffersFromTheAnswers() throws IOException {
    Script script = new Script();
    // OTHER kills too, but only through C19, a point the answer's line never uses and two lines
    // from OTHER (out of reach of the edits next to it): a white stone there leaves one answer.
    script.lifeAfterPercent = m -> m == ANSWER || m == OTHER ? -90 : 90;
    script.otherPvTail = new String[] {"C19", "A17"};
    int c19 = 2;
    script.otherFailsWithWhiteAt = c19;
    script.mainLine = new String[] {"C17", "B19", "A18", "A17", "A19"};
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, stats.uniqueAfterEdits);
    assertEquals(1, found.size());
    assertEquals(TsumegoPosition.WHITE, found.get(0).stones[c19]);
    assertEquals("+W@" + c19, found.get(0).edits.get(0));
  }

  @Test
  void trapsCheckedSideBySideGiveTheSameProblems() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    TrapHunt hunt =
        new TrapHunt(
            new KataGoJudge(script),
            new TrapHunt.Settings(10, 3, 2, 4, 2).inParallel(4),
            new Random(1));
    List<ShapeMiner.Position> positions = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      positions.add(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK));
    }
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found = hunt.hunt(positions, stats);
    assertEquals(6, found.size());
    assertEquals(6, stats.traps);
    assertEquals(6, stats.confirmed);
    for (TrapHunt.Found f : found) {
      assertEquals(ANSWER, f.answer);
      assertArrayEquals(found.get(0).mainLine, f.mainLine);
    }
  }

  @Test
  void dropsATrapWhoseRefutationTheNetworkSeesAtOnce() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // Right after the instinctive move, before White's refuting reply, the raw network already
    // sees that White lives.
    script.rawSeesRefutationAfter = 1;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.shallowTrap);
    // Seen only after the refuting reply and Black's next move: kept.
    script.rawSeesRefutationAfter = 3;
    assertEquals(
        1,
        hunt(script)
            .hunt(
                List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)),
                new TrapHunt.Stats())
            .size());
  }

  @Test
  void measuresHowFarTheAnswerMustBeReadBeforeTheNetworkSeesIt() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.rawSeesKillAfter = 4;
    List<TrapHunt.Found> found =
        hunt(script)
            .hunt(
                List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)),
                new TrapHunt.Stats());
    assertEquals(1, found.size());
    assertEquals(4, found.get(0).readingDepth);
  }

  @Test
  void dropsAProblemWhoseAnswerALongerSearchRefutes() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // The hunt searches 10 visits; the confirmation, 40, finds that White lives after the answer.
    script.deepVisits = 10 * TrapHunt.CONFIRM_FACTOR;
    script.deepAnswerPercent = 90;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.unique);
    assertEquals(0, stats.confirmed);
  }

  @Test
  void ratesTheProblemByTheWeakestRankWhoseInstinctFindsTheAnswer() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.humanFindsFrom = TrapHunt.rankIndex("rank_7d");
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        huntFrom5d(script)
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    assertEquals(TrapHunt.rankIndex("rank_7d"), found.get(0).humanRank);
  }

  @Test
  void aHiddenLaterKeyMoveMakesTheProblemHarder() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.humanFindsFrom = TrapHunt.rankIndex("rank_7d");
    // Black's second key move (A18, after White's B19) only a 9d plays by instinct.
    script.humanFindsLaterFrom = TrapHunt.rankIndex("rank_9d");
    List<TrapHunt.Found> found =
        huntFrom5d(script)
            .hunt(
                List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)),
                new TrapHunt.Stats());
    assertEquals(1, found.size());
    assertEquals(TrapHunt.rankIndex("rank_9d"), found.get(0).humanRank);
  }

  @Test
  void aProblemWhoseLaterKeyMovesA5dFindsByInstinctHasOneSurpriseOnly() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.humanFindsFrom = TrapHunt.rankIndex("rank_7d");
    script.humanFindsLaterFrom = TrapHunt.rankIndex("rank_3d");
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> near = new ArrayList<>();
    TrapHunt hunt = huntFrom5d(script);
    hunt.onNearMiss(near::add);
    assertTrue(
        hunt.hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats)
            .isEmpty());
    assertEquals(1, stats.oneHiddenMove);
    assertEquals(1, near.size());
    assertEquals("one hidden move", near.get(0).dropped);
  }

  @Test
  void aProblemA5dSolvesByInstinctIsNoTrap() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // KataGo's own network plays INSTINCT, which fails, but a 3d's (and so a 5d's) instinct is the
    // answer: with a human model the trap is the 5d's move, so there is none.
    script.humanFindsFrom = TrapHunt.rankIndex("rank_3d");
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        huntFrom5d(script)
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    // Without a human model the same script gives a problem (the first test).
    assertTrue(found.isEmpty());
  }

  private static TrapHunt huntFrom5d(Script script) {
    return new TrapHunt(
        new KataGoJudge(script),
        new TrapHunt.Settings(10, 3, 2, 4, 2, TrapHunt.rankIndex("rank_5d")),
        new Random(1));
  }

  @Test
  void aDefenderThatCouldWalkOutIsSkippedBeforeAnySearch() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    byte[] shape = shape();
    // Without the wall's corner stone White walks out between (2, 3) and (3, 1).
    shape[2 * N + 3] = TsumegoPosition.EMPTY;
    assertFalse(TrapHunt.enclosed(shape, TsumegoPosition.WHITE));
    assertTrue(TrapHunt.enclosed(shape(), TsumegoPosition.WHITE));
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape, TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.open);
    assertEquals(1, stats.positions);
    assertEquals(0, stats.traps);
  }

  @Test
  void trimsStonesTheProblemDoesWithout() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    byte[] shape = shape();
    // A stray black stone far from the problem: the trimmer takes it away first.
    shape[8 * N + 8] = TsumegoPosition.BLACK;
    List<TrapHunt.Found> found =
        hunt(script)
            .hunt(
                List.of(new ShapeMiner.Position(shape, TsumegoPosition.BLACK)),
                new TrapHunt.Stats());
    assertEquals(1, found.size());
    assertEquals(TsumegoPosition.EMPTY, found.get(0).stones[8 * N + 8]);
    assertEquals("-@" + (8 * N + 8), found.get(0).edits.get(0));
  }

  @Test
  void dropsAnAnswerNotEvenA9dWouldLookAt() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.humanFindsFrom = TrapHunt.RANKS.length; // no profile's instinct is the answer
    script.answerShare9d = 0.005;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        huntFrom5d(script)
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.unnatural);
  }

  @Test
  void dropsAProblemWhoseMainLineIsShort() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.mainLine = new String[] {"C17", "B19", "A18"};
    TrapHunt.Stats stats = new TrapHunt.Stats();
    TrapHunt hunt = hunt(script);
    List<TrapHunt.Found> near = new java.util.concurrent.CopyOnWriteArrayList<>();
    hunt.onNearMiss(near::add);
    List<TrapHunt.Found> found =
        hunt.hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.shortLine);
    // Kept aside for checking the rule, with its short line.
    assertEquals(1, near.size());
    assertEquals(ANSWER, near.get(0).answer);
    assertTrue(near.get(0).mainLine.length < TrapHunt.MIN_MAIN_LINE);
  }

  @Test
  void theMainLineEndsBeforeAReplyThatTwoMovesAnswer() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // After the answer and White's B19, A19 kills as well as A18: the reading ends at the answer,
    // and a one-move problem is too short to keep.
    script.secondAnswerAt = 2;
    TrapHunt hunt = hunt(script);
    assertArrayEquals(
        new int[] {ANSWER}, hunt.mainLine(shape(), TsumegoPosition.BLACK, true, ANSWER, 10));
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt.hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.confirmed);
    assertEquals(1, stats.shortLine);
  }

  @Test
  void dropsAProblemWhoseAnswerIsRefutedLaterInItsOwnLine() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // After the answer and White's B19, no black move kills any more.
    script.refutedAt = 2;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.refutedLater);
  }

  @Test
  void theMainLineGoesOnWhileEachKillingMoveIsNeededAndTheOnlyOne() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    TrapHunt hunt = hunt(script);
    int b19 = 1;
    int a18 = N;
    int a17 = 2 * N;
    int c19 = 2;
    assertArrayEquals(
        new int[] {ANSWER, b19, a18, a17, c19},
        hunt.mainLine(shape(), TsumegoPosition.BLACK, true, ANSWER, 10));
    // Once Black could ignore White's A17, the line ends at Black's A18 (a new engine link: the
    // first one keeps its answers).
    script.settledAfter = 4;
    assertArrayEquals(
        new int[] {ANSWER, b19, a18},
        hunt(script).mainLine(shape(), TsumegoPosition.BLACK, true, ANSWER, 10));
  }

  @Test
  void aSettledPositionCostsNoTrapSearch() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.settledAlive = true;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.settled);
    assertEquals(0, stats.traps);
    assertEquals(0, script.restricted, "no search of a first move");
  }

  @Test
  void dropsAPositionWhereTheInstinctiveMoveWorks() throws IOException {
    Script script = new Script();
    // Every first move kills: Black's instinct works, and White has no living move at all.
    script.lifeAfterPercent = m -> -90;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(0, stats.hiddenAnswer);
  }

  @Test
  void dropsAProblemWithASecondAnswerThatNoEditRemoves() throws IOException {
    Script script = new Script();
    // The other candidate kills too, whatever the shape around it.
    script.lifeAfterPercent = m -> m == ANSWER || m == OTHER ? -90 : 90;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.hiddenAnswer);
    assertEquals(0, stats.unique + stats.uniqueAfterEdits);
  }

  @Test
  void anOpenShapeThatLivesWithTheFrameFurtherAwayIsToldApart() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // Unrestricted searches: dead with Black first only while the frame is two lines away.
    KataGoJudge.Link open =
        new KataGoJudge.Link() {
          @Override
          public void send(String line) {
            JSONObject q = new JSONObject(line);
            boolean wide = q.getJSONArray("initialStones").length() < frameStones();
            script.send(line);
            if (wide && q.optJSONArray("allowMoves") == null) {
              String reply = script.replies.pollLast();
              JSONObject r = new JSONObject(reply);
              JSONArray own = r.getJSONArray("ownership");
              for (int i = 0; i < own.length(); i++) {
                own.put(i, -0.9);
              }
              script.replies.add(r.toString());
            }
          }

          @Override
          public String receive() {
            return script.receive();
          }

          @Override
          public void close() {}
        };
    TrapHunt hunt =
        new TrapHunt(new KataGoJudge(open), new TrapHunt.Settings(10, 3, 2, 4, 2), new Random(1));
    assertTrue(hunt.unsettled(shape(), TsumegoPosition.BLACK, TsumegoJudge.MARGIN));
    assertFalse(hunt.unsettled(shape(), TsumegoPosition.BLACK, TrapHunt.WIDE_MARGIN));
  }

  private static int frameStones() {
    TsumegoJudge.Problem p = new TsumegoJudge.Problem(shape(), N, N, TsumegoPosition.BLACK);
    int n = 0;
    for (byte b : p.framed().stones) {
      if (b != TsumegoPosition.EMPTY) {
        n++;
      }
    }
    return n;
  }

  @Test
  void sgfShowsBlackToPlayInTheTopRightCornerWithEveryLine() {
    TrapHunt.Found f =
        new TrapHunt.Found(
            shape(),
            TsumegoPosition.WHITE,
            true,
            ANSWER,
            INSTINCT,
            0.05f,
            new int[] {ANSWER, 1},
            List.of(new int[] {INSTINCT, 2}, new int[] {OTHER, 3}),
            List.of(),
            false);
    String sgf = HuntedSgf.write(f, "task", "note", "right", "wrong", "app");
    assertTrue(sgf.contains("C[task\nnote]"), sgf);
    // White was to play, so the colours are swapped: the white attacker's stones are shown black.
    assertTrue(sgf.contains("PL[B]"));
    String black = list(sgf, "AB");
    String white = list(sgf, "AW");
    for (String p : new String[] {"rb", "qb", "rc"}) {
      assertTrue(black.contains("[" + p + "]"), black);
    }
    for (String p : new String[] {"pa", "pb", "pc", "sd", "rd", "qd"}) {
      assertTrue(white.contains("[" + p + "]"), white);
    }
    // Only the problem's own stones: no frame filling the rest of the board.
    assertEquals(3, black.length() / 4, black);
    assertEquals(6, white.length() / 4, white);
    assertFalse(black.contains("[aa]") || white.contains("[aa]"), sgf);
    assertTrue(sgf.contains("(;B[qc];W[ra]C[right])"), sgf);
    assertTrue(sgf.contains("(;B[sa]C[wrong];W[qa])"), sgf);
    assertTrue(sgf.contains("(;B[sb]C[wrong];W[pa])"), sgf);
    assertArrayEquals(new int[] {ANSWER, 1}, f.mainLine);
  }

  private static String list(String sgf, String key) {
    int start = sgf.indexOf(key + "[") + key.length();
    int end = start;
    while (end < sgf.length() && sgf.charAt(end) == '[') {
      end = sgf.indexOf(']', end) + 1;
    }
    return sgf.substring(start, end);
  }
}
