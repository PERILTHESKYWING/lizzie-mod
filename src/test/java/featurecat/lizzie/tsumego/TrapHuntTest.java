package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.Consumer;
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

    /** Moves of the line after which the killing move looks unclear below unclearBelowVisits. */
    int unclearAt = -1;

    int unclearBelowVisits;

    /** A point where a white stone keeps White's replies threats: Black can never pass. */
    int threatWithWhiteAt = -1;

    /** Moves of the line after which {@link #secondAnswer} kills too. */
    int secondAnswerAt = -1;

    int secondAnswer = INSTINCT;

    /** Another move of the line after which {@link #secondAnswer} kills too. */
    int secondAnswerAlsoAt = -1;

    /** A point where a white stone makes {@link #secondAnswer} fail at secondAnswerAt. */
    int secondFailsWithWhiteAt = -1;

    /** The engine's line after {@link #secondAnswer} at secondAnswerAt, when it differs. */
    String[] secondPvTail;

    /** Moves of the line after which no black move kills. */
    int refutedAt = -1;

    /** The engine's line after OTHER, when it differs from the answer's. */
    String[] otherPvTail;

    /** A point where a white stone makes OTHER fail. */
    int otherFailsWithWhiteAt = -1;

    /** The engine's line after INSTINCT, when it differs from the answer's. */
    String[] instinctPvTail;

    /** A point where a white stone makes INSTINCT fail. */
    int instinctFailsWithWhiteAt = -1;

    /** OTHER kills only by ko: with ko threats for White in the frame White lives after it. */
    boolean otherNeedsKo;

    /** Below this many visits, a search of the bare position with Black to play reads as open. */
    int rootOpenBelowVisits;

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

    /**
     * The answer wins only by ko: with ko threats for White in the frame (a black threat block in
     * the far corner, where the frame without threats is White's) White lives after it.
     */
    boolean answerNeedsKo;

    /**
     * The answer works only while the frame stands two lines away (a frame stone at G19): further
     * away, White gets out through a gap.
     */
    boolean answerNeedsNearFrame;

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
        whiteLife = k >= settledAfter && !hasStone(q, "W", threatWithWhiteAt) ? -0.9 : 0.9;
      } else if (k > 0
          && allow != null
          && allow.getJSONObject(0).getJSONArray("moves").length() == 1) {
        first = KataGoJudge.point(allow.getJSONObject(0).getJSONArray("moves").getString(0), N, N);
        boolean second =
            (k == secondAnswerAt || k == secondAnswerAlsoAt)
                && first == secondAnswer
                && !hasStone(q, "W", secondFailsWithWhiteAt);
        boolean kills =
            k != refutedAt
                && ((k < mainLine.length && first == KataGoJudge.point(mainLine[k], N, N))
                    || second);
        whiteLife = kills ? -0.9 : 0.9;
        if (kills && k == unclearAt && q.getInt("maxVisits") < unclearBelowVisits) {
          whiteLife = 0.0;
        }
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
        if (first == OTHER && otherNeedsKo && hasStone(q, "B", N * N - 1)) {
          whiteLife = 0.9;
        }
        if (first == INSTINCT && hasStone(q, "W", instinctFailsWithWhiteAt)) {
          whiteLife = 0.9;
        }
        if (first == ANSWER && answerNeedsKo && hasStone(q, "B", N * N - 1)) {
          whiteLife = 0.9;
        }
        if (first == ANSWER && answerNeedsNearFrame && !hasStone(q, "B", 6)) {
          whiteLife = 0.9;
        }
        if (first == ANSWER && q.getInt("maxVisits") >= deepVisits) {
          whiteLife = deepAnswerPercent / 100.0;
        } else if (deepLifeAfterPercent != null && q.getInt("maxVisits") >= deepVisits) {
          whiteLife = deepLifeAfterPercent.applyAsInt(first) / 100.0;
        }
      } else {
        whiteLife = blackToPlay && !settledAlive ? -0.9 : 0.9;
        if (blackToPlay && !settledAlive && q.getInt("maxVisits") < rootOpenBelowVisits) {
          whiteLife = 0.0;
        }
      }
      JSONArray own = new JSONArray();
      JSONArray policy = new JSONArray();
      for (int i = 0; i < N * N; i++) {
        own.put(-whiteLife);
        double share = i == INSTINCT ? 0.5 : i == OTHER ? 0.2 : i == ANSWER ? 0.05 : 0.001;
        policy.put(secondAnswerAt >= 0 && i == secondAnswer ? 0.3 : share);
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
      String[] tail = best == OTHER && otherPvTail != null ? otherPvTail : pvTail;
      if (best == INSTINCT && instinctPvTail != null) {
        tail = instinctPvTail;
      }
      if (k == secondAnswerAt && best == secondAnswer && secondPvTail != null) {
        tail = secondPvTail;
      }
      for (String m : tail) {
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

    private static boolean hasStone(JSONObject q, String colour, int point) {
      if (point < 0) {
        return false;
      }
      String at = KataGoJudge.coordinate(point % N, point / N, N);
      JSONArray stones = q.getJSONArray("initialStones");
      for (int i = 0; i < stones.length(); i++) {
        JSONArray stone = stones.getJSONArray(i);
        if (stone.getString(0).equals(colour) && stone.getString(1).equals(at)) {
          return true;
        }
      }
      return false;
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
    // White's instinct lives, so the live goal is checked for a hidden second answer too.
    assertEquals(1, stats.obvious);
    assertEquals(2, stats.unsettled);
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
    TrapHunt hunt = hunt(script);
    List<Integer> levels = new ArrayList<>();
    hunt.onReached((m, shape, level) -> levels.add(level));
    List<TrapHunt.Found> found =
        hunt.hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK, sample)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.confirmed);
    assertEquals(1, stats.copies);
    // The live goal's check got further than the copy, which shows no tesuji of its own.
    assertEquals(List.of(SeedPool.ANSWERED), levels);
    TrapHunt.Stats copy = new TrapHunt.Stats();
    copy.add(
        s -> {
          s.unsettled = s.hiddenAnswer = s.unique = s.confirmed = 1;
          s.copies = 1;
        });
    assertEquals(SeedPool.UNSETTLED, TrapHunt.level(copy));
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
      // Six positions, told apart by a far black stone: the hunt skips a position seen before.
      byte[] stones = shape();
      stones[15 * N + 8 + i] = TsumegoPosition.BLACK;
      positions.add(new ShapeMiner.Position(stones, TsumegoPosition.BLACK));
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
  void keepsAnAnswerThatKillsOnlyByKoAndLabelsIt() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.answerNeedsKo = true;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    assertEquals(1, found.get(0).koLevel, "one ko threat for White saves it: a ko");
    assertEquals(1, stats.ko);
    assertEquals(0, stats.notAsDrawn);
  }

  @Test
  void aCleanAnswerHoldsAgainstEveryKoThreat() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    List<TrapHunt.Found> found =
        hunt(script)
            .hunt(
                List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)),
                new TrapHunt.Stats());
    assertEquals(0, found.get(0).koLevel);
  }

  @Test
  void dropsAnAnswerThatAGapInTheWallUndoes() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.answerNeedsNearFrame = true;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.notAsDrawn);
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
  void keepsAProblemThatStartsWithTheNaturalMoveWhenALaterKeyMoveIsHidden() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // Every rank plays the answer by instinct, and it is the only move that kills; a 5d misses
    // Black's later key moves (only from 7d), as in a third of XIAO's real 5D-7D problems.
    script.humanFindsFrom = 0;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        huntFrom5d(script)
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    TrapHunt.Found f = found.get(0);
    assertEquals(ANSWER, f.answer);
    assertEquals(-1, f.instinct, "no trap: the first move is the natural one");
    assertEquals(TrapHunt.rankIndex("rank_7d"), f.humanRank);
    assertEquals(1, stats.natural);
    assertEquals(1, stats.naturalConfirmed);
  }

  @Test
  void dropsANaturalStartWhoseLaterKeyMovesAreInstinctiveToo() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.humanFindsFrom = 0;
    script.humanFindsLaterFrom = TrapHunt.rankIndex("rank_1d");
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        huntFrom5d(script)
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.naturalShallow);
    assertEquals(0, stats.confirmed);
  }

  @Test
  void aNaturalStartNeedsAHumanModel() throws IOException {
    Script script = new Script();
    // Only the instinct (A19) kills; without a human model nothing tells a later move's difficulty.
    script.lifeAfterPercent = m -> m == INSTINCT ? -90 : 90;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(0, stats.natural);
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
    // ...and its later key moves are instinctive too: nothing in it is hard for a 5d.
    script.humanFindsLaterFrom = TrapHunt.rankIndex("rank_3d");
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        huntFrom5d(script)
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    // Without a human model the same script gives a problem (the first test).
    assertTrue(found.isEmpty());
    assertEquals(1, stats.naturalShallow);
    assertEquals(0, stats.confirmed);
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
  void theMainLineGoesOnThroughAStepThatTwoMovesAnswer() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // After the answer and White's B19, A19 kills as well as A18: a harmless choice in a real
    // problem. The line goes on with the engine's A18; that step is no key move, the last one is.
    script.secondAnswerAt = 2;
    TrapHunt hunt = hunt(script);
    TrapHunt.LineEnd end = new TrapHunt.LineEnd();
    int[] line = hunt.mainLine(shape(), TsumegoPosition.BLACK, true, ANSWER, 10, end);
    assertEquals(5, line.length);
    assertEquals(KataGoJudge.point("A18", N, N), line[2]);
    assertEquals(List.of(0, 4), end.keys);
    assertEquals(2, end.firstChoice.length);
    assertEquals(2, end.choiceAt.length);
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt.hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    assertEquals(0, stats.shortLine);
  }

  @Test
  void aLineWithChoicesAtEveryLaterStepHasOneKeyMoveAndIsTooShallow() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.secondAnswerAt = 2;
    script.secondAnswerAlsoAt = 4;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    // No edits: here they would only take the line's own last point.
    List<TrapHunt.Found> found =
        new TrapHunt(new KataGoJudge(script), new TrapHunt.Settings(10, 3, 0, 4, 2), new Random(1))
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.confirmed);
    assertEquals(1, stats.shortLine);
  }

  @Test
  void aShortLineGrowsWhenAStoneLeavesOneKillingMoveWhereThereWereTwo() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // After the answer and White's B19, and again two moves later, D19 kills as well as the line's
    // move, unless White has D18: a white stone there makes every step after the answer a key move.
    int d19 = 3;
    int d18 = N + 3;
    script.secondAnswerAt = 2;
    script.secondAnswerAlsoAt = 4;
    script.secondAnswer = d19;
    script.secondFailsWithWhiteAt = d18;
    script.pvTail = new String[] {"A17"};
    script.secondPvTail = new String[] {"D18"};
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script)
            .hunt(List.of(new ShapeMiner.Position(roomyShape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    assertEquals(1, stats.deepened);
    assertEquals(0, stats.shortLine);
    TrapHunt.Found f = found.get(0);
    assertEquals(TsumegoPosition.WHITE, f.stones[d18]);
    assertEquals(TrapHunt.MIN_MAIN_LINE, f.mainLine.length);
    assertTrue(f.edits.contains("+W@" + d18), f.edits.toString());
  }

  @Test
  void aOneMoveProblemGrowsWhenAStoneMakesTheReplyAThreat() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // The answer settles everything: after White's B19 Black could pass. With a white stone on
    // D17, White's replies need answers all the way down the line.
    int d17 = 2 * N + 3;
    script.settledAfter = 2;
    script.threatWithWhiteAt = d17;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        new TrapHunt(new KataGoJudge(script), new TrapHunt.Settings(10, 3, 2, 12, 2), new Random(1))
            .hunt(List.of(new ShapeMiner.Position(roomyShape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    assertEquals(1, stats.deepened);
    assertEquals(TsumegoPosition.WHITE, found.get(0).stones[d17]);
    assertEquals(TrapHunt.MIN_MAIN_LINE, found.get(0).mainLine.length);
  }

  @Test
  void aShortLineSaysWhyItEnded() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // After the answer Black could pass: White's B19 needs no answer, and no stone changes that.
    script.settledAfter = 2;
    TrapHunt hunt = hunt(script);
    List<TrapHunt.Found> near = new java.util.concurrent.CopyOnWriteArrayList<>();
    hunt.onNearMiss(near::add);
    TrapHunt.Stats stats = new TrapHunt.Stats();
    hunt.hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(0, stats.deepened);
    assertEquals(1, near.size());
    assertEquals(
        "short line (1 of 2 key moves), nothing to answer after move 1", near.get(0).dropped);
  }

  @Test
  void calibrationMeasuresASampleAsTheHuntWould() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    SampleCalibration c = new SampleCalibration(hunt(script), 10);
    SampleCalibration.Row r = c.measure(7, roomyShape());
    assertEquals("kill", r.goal);
    assertEquals(1, r.killWorking);
    assertEquals(ANSWER, r.answer);
    assertEquals(TrapHunt.MIN_MAIN_LINE, r.mainLine);
    assertFalse(r.instinctFinds, "the instinct (A19) is not the answer");
    assertTrue(r.csv().startsWith("7,B,kill,1,"), r.csv());
    assertEquals(0, r.secondAnswers);
    assertEquals(0.05f, r.prior, 1e-6);
    assertEquals(
        SampleCalibration.Row.HEADER.split(",").length, r.csv().split(",", -1).length, r.csv());
    List<String> summary = SampleCalibration.summary(List.of(r));
    assertTrue(
        summary
            .get(1)
            .contains("one answer (no second the hunt counts) 1, the 5d instinct finds it 0"),
        summary.toString());
    assertTrue(summary.get(1).endsWith("moves 1"), summary.toString());
    assertEquals(
        "a key move the 5d instinct misses 1; one first move, deep enough and such a move 1",
        summary.get(2));
    assertEquals("median answer share: no human model", summary.get(3));
  }

  @Test
  void calibrationCountsSecondAnswersAsTheHuntDoes() throws IOException {
    Script script = new Script();
    // White lives after no move of its own (40% fails to kill but does not live), so the goal is
    // to kill; the other killing move only wins a ko, and the answer kills cleanly.
    script.lifeAfterPercent = m -> m == ANSWER ? -95 : m == OTHER ? -90 : 40;
    script.otherNeedsKo = true;
    SampleCalibration.Row r = new SampleCalibration(hunt(script), 10).measure(3, roomyShape());
    assertEquals(ANSWER, r.answer, r.csv());
    assertEquals(2, r.killWorking);
    assertEquals(0, r.secondAnswers);
    assertTrue(
        SampleCalibration.summary(List.of(r))
            .get(1)
            .contains("one answer (no second the hunt counts) 1"));
    script.otherNeedsKo = false;
    assertEquals(1, new SampleCalibration(hunt(script), 10).measure(3, roomyShape()).secondAnswers);
  }

  @Test
  void calibrationRecordsEachHumanProfilesShareOfTheAnswer() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    script.humanFindsFrom = TrapHunt.rankIndex("rank_7d");
    SampleCalibration.Row r = new SampleCalibration(hunt(script), 10).measure(0, roomyShape());
    assertEquals(TrapHunt.rankIndex("rank_7d"), r.humanRank);
    assertEquals(0.6f, r.shares[TrapHunt.rankIndex("rank_9d")], 1e-6);
    assertEquals(0.001f, r.shares[TrapHunt.rankIndex("rank_5d")], 1e-6);
    assertTrue(r.csv().endsWith(",0.6000,0.6000"), r.csv());
    assertTrue(
        SampleCalibration.medianShares(List.of(r)).endsWith("rank_7d 0.600 rank_9d 0.600"),
        SampleCalibration.medianShares(List.of(r)));
  }

  @Test
  void calibrationTellsSettledSamplesAndOnesWithoutAShutInColour() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> 90;
    script.settledAlive = true;
    SampleCalibration c = new SampleCalibration(hunt(script), 10);
    assertEquals("settled", c.measure(0, roomyShape()).goal);
    byte[] lone = new byte[N * N];
    lone[3 * N + 3] = TsumegoPosition.BLACK;
    assertEquals("no shut-in colour", c.measure(1, lone).goal);
  }

  /** White's three stones with room around them inside a black wall on the fifth lines. */
  private static byte[] roomyShape() {
    byte[] s = new byte[N * N];
    int[][] white = {{1, 1}, {2, 1}, {1, 2}};
    for (int[] p : white) {
      s[p[1] * N + p[0]] = TsumegoPosition.WHITE;
    }
    for (int i = 0; i <= 4; i++) {
      s[4 * N + i] = TsumegoPosition.BLACK;
      s[i * N + 4] = TsumegoPosition.BLACK;
    }
    return s;
  }

  @Test
  void aMainLineMoveLeftUnclearIsSearchedAgainWithMoreVisits() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // After the answer and White's B19, A18 kills, but 10 visits cannot tell.
    script.unclearAt = 2;
    script.unclearBelowVisits = 10 * MainLines.LINE_SETTLE_FACTOR;
    assertEquals(
        TrapHunt.MIN_MAIN_LINE,
        hunt(script).mainLine(shape(), TsumegoPosition.BLACK, true, ANSWER, 10).length);
    // With even the second search unclear, the line ends at the answer.
    script.unclearBelowVisits = Integer.MAX_VALUE;
    TrapHunt.LineEnd end = new TrapHunt.LineEnd();
    assertArrayEquals(
        new int[] {ANSWER},
        hunt(script).mainLine(shape(), TsumegoPosition.BLACK, true, ANSWER, 10, end));
    assertEquals(TrapHunt.LineEnd.UNCLEAR, end.reason);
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
  void aPositionCheckedBeforeCostsNoSearch() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    TrapHunt hunt = hunt(script);
    TrapHunt.Stats stats = new TrapHunt.Stats();
    assertEquals(
        1,
        hunt.hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats).size());
    int queries = script.queries;
    List<TrapHunt.Found> again =
        hunt.hunt(
            List.of(
                new ShapeMiner.Position(shape(), TsumegoPosition.BLACK),
                new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)),
            stats);
    assertTrue(again.isEmpty());
    assertEquals(2, stats.repeats);
    assertEquals(queries, script.queries, "no search for a position seen before");
    // The same stones attacked by the other colour are another position.
    assertEquals(
        TrapHunt.seenKey(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)),
        TrapHunt.seenKey(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)));
    assertFalse(
        TrapHunt.seenKey(new ShapeMiner.Position(shape(), TsumegoPosition.WHITE))
            .equals(TrapHunt.seenKey(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK))));
  }

  @Test
  void tellsHowFarEachPositionGotWithTheShapeItGotThereWith() throws IOException {
    assertEquals(List.of(SeedPool.FOUND), levels(script -> {}));
    assertEquals(
        List.of(SeedPool.NEAR),
        levels(script -> script.mainLine = new String[] {"C17", "B19", "A18"}));
    assertEquals(List.of(SeedPool.ANSWERED), levels(script -> script.lifeAfterPercent = m -> -90));
    assertEquals(List.of(0), levels(script -> script.settledAlive = true));
  }

  /** The levels {@link TrapHunt#onReached} hears for the usual shape, after {@code setup}. */
  private static List<Integer> levels(Consumer<Script> setup) throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    setup.accept(script);
    TrapHunt hunt = hunt(script);
    List<Integer> levels = new ArrayList<>();
    List<TrapHunt.Found> near = new ArrayList<>();
    hunt.onNearMiss(near::add);
    hunt.onReached(
        (m, shape, level) -> {
          levels.add(level);
          if (level == SeedPool.NEAR) {
            assertSame(near.get(0).stones, shape, "a near miss is kept as the hunt left it");
          }
        });
    hunt.hunt(
        List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), new TrapHunt.Stats());
    return levels;
  }

  @Test
  void oneChecksCountsAddUpWithEveryCounter() {
    TrapHunt.Stats one = new TrapHunt.Stats();
    for (Field f : TrapHunt.Stats.class.getFields()) {
      if (f.getType() == long.class) {
        one.add(
            s -> {
              try {
                f.setLong(s, 1);
              } catch (IllegalAccessException e) {
                throw new AssertionError(e);
              }
            });
      }
    }
    TrapHunt.Stats total = new TrapHunt.Stats();
    total.plus(one);
    total.plus(one);
    TrapHunt.Stats copy = total.copy();
    for (Field f : TrapHunt.Stats.class.getFields()) {
      if (f.getType() == long.class) {
        try {
          assertEquals(2, f.getLong(copy), f.getName());
        } catch (IllegalAccessException e) {
          throw new AssertionError(e);
        }
      }
    }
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
  void dropsAPositionWhereEveryMoveWorks() throws IOException {
    Script script = new Script();
    // Every first move kills: Black's instinct works, and so does any other move.
    script.lifeAfterPercent = m -> -90;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.obvious);
    assertEquals(1, stats.hiddenAnswer);
    assertEquals(1, stats.editsFailed, "no edit leaves one move that kills");
  }

  @Test
  void editsAnObviousMoveThatWorksIntoATrapWhenAHiddenAnswerWorksToo() throws IOException {
    Script script = new Script();
    // Black's instinct (A19) kills as well as the hidden answer, but only through C19, a point the
    // answer's line never uses: with a white stone there the instinct fails and the answer is the
    // only move, as XIAO makes a problem (the tesuji first, then the shape that leaves only it).
    script.lifeAfterPercent = m -> m == ANSWER || m == INSTINCT ? -90 : 90;
    script.instinctPvTail = new String[] {"C19", "A17"};
    int c19 = 2;
    script.instinctFailsWithWhiteAt = c19;
    script.mainLine = new String[] {"C17", "B19", "A18", "A17", "A19"};
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    TrapHunt.Found f = found.get(0);
    assertEquals(ANSWER, f.answer);
    assertEquals(INSTINCT, f.instinct);
    assertEquals(TsumegoPosition.WHITE, f.stones[c19]);
    assertEquals("+W@" + c19, f.edits.get(0));
    assertEquals(INSTINCT, f.wrongLines.get(0)[0], "the edited instinct is the trap");
    assertEquals(1, stats.obvious);
    assertEquals(1, stats.obviousConfirmed);
  }

  @Test
  void aSecondMoveThatKillsOnlyByKoIsNoSecondAnswerToACleanKill() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER || m == OTHER ? -90 : 90;
    script.otherNeedsKo = true;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    assertEquals(ANSWER, found.get(0).answer);
    assertTrue(found.get(0).edits.isEmpty(), found.get(0).edits.toString());
    assertEquals(1, stats.unique);
  }

  @Test
  void aSecondMoveThatKillsOnlyByKoStillCountsWhenTheAnswerNeedsAKoToo() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER || m == OTHER ? -90 : 90;
    script.otherNeedsKo = true;
    script.answerNeedsKo = true;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(0, stats.unique);
  }

  @Test
  void readsFurtherWhereAShortSearchLeavesTheVerdictOpen() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // With Black first the kill shows only from 40 visits on: the hunt searches with 10, then 40.
    script.rootOpenBelowVisits = 40;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertEquals(1, found.size());
    assertEquals(ANSWER, found.get(0).answer);
    assertEquals(0, stats.settled);
    assertEquals(1, stats.undecidedDeeper);
    assertTrue(stats.searchedDeeper >= 1, "searched again at 40 visits");
  }

  @Test
  void aBatchIsScreenedWithOneDeeperSearchOnly() throws IOException {
    Script script = new Script();
    script.lifeAfterPercent = m -> m == ANSWER ? -90 : 90;
    // Clear at 160 visits, but screening a batch reads to 40 only.
    script.rootOpenBelowVisits = 100;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        hunt(script).hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.settled);
    assertEquals(0, stats.undecidedDeeper);
    assertEquals(1, stats.searchedDeeper, "the open side at 40 visits, no further");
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
    assertEquals(1, stats.editsFailed);
    assertEquals(0, stats.manyAnswers);
  }

  @Test
  void countsAProblemWithMoreSecondAnswersThanEditsTry() throws IOException {
    Script script = new Script();
    // Every candidate but the instinct kills: more second answers than the edits take on.
    script.lifeAfterPercent = m -> m == INSTINCT ? 90 : -90;
    TrapHunt.Stats stats = new TrapHunt.Stats();
    List<TrapHunt.Found> found =
        new TrapHunt(new KataGoJudge(script), new TrapHunt.Settings(10, 6, 2, 4, 2), new Random(1))
            .hunt(List.of(new ShapeMiner.Position(shape(), TsumegoPosition.BLACK)), stats);
    assertTrue(found.isEmpty());
    assertEquals(1, stats.manyAnswers);
    assertEquals(0, stats.editsFailed);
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
