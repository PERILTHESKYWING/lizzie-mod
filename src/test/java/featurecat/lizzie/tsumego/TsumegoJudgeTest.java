package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class TsumegoJudgeTest {
  private static final int N = 19;

  /** Answers every query with ownership +own for Black stones' points, in reverse order. */
  private static final class FakeEngine implements KataGoJudge.Link {
    final List<JSONObject> sent = new ArrayList<>();
    final Deque<String> replies = new ArrayDeque<>();
    float blackOwnership = 0.8f;

    @Override
    public void send(String line) {
      JSONObject q = new JSONObject(line);
      sent.add(q);
      JSONArray own = new JSONArray();
      for (int i = 0; i < N * N; i++) {
        own.put(blackOwnership);
      }
      JSONObject r =
          new JSONObject()
              .put("id", q.getString("id"))
              .put("ownership", own)
              .put("rootInfo", new JSONObject().put("winrate", 0.7))
              .put(
                  "moveInfos",
                  new JSONArray()
                      .put(new JSONObject().put("move", "R17").put("visits", 9).put("winrate", 0.7))
                      .put(
                          new JSONObject()
                              .put("move", "pass")
                              .put("visits", 1)
                              .put("winrate", 0.1)));
      replies.addFirst(r.toString());
      replies.addFirst("a warning line that is not JSON");
    }

    @Override
    public String receive() {
      return replies.pollFirst();
    }

    @Override
    public void close() {}
  }

  private static byte[] corner() {
    // A white group in the top-right corner surrounded by black stones.
    byte[] s = new byte[N * N];
    int[][] white = {{16, 0}, {16, 1}, {17, 1}, {18, 1}};
    int[][] black = {{15, 0}, {15, 1}, {15, 2}, {16, 2}, {17, 2}, {18, 2}};
    for (int[] p : white) {
      s[p[1] * N + p[0]] = TsumegoPosition.WHITE;
    }
    for (int[] p : black) {
      s[p[1] * N + p[0]] = TsumegoPosition.BLACK;
    }
    return s;
  }

  @Test
  void answersComeBackInQueryOrderWhateverOrderTheEngineUses() throws IOException {
    FakeEngine fake = new FakeEngine();
    KataGoJudge engine = new KataGoJudge(fake);
    List<KataGoJudge.Query> qs = new ArrayList<>();
    qs.add(new KataGoJudge.Query(new byte[N * N], N, N, 7.5, TsumegoPosition.BLACK, 10));
    qs.add(new KataGoJudge.Query(new byte[N * N], N, N, 7.5, TsumegoPosition.WHITE, 20));
    List<KataGoJudge.Answer> answers = engine.ask(qs);
    assertEquals(2, answers.size());
    assertEquals("B", fake.sent.get(0).getString("initialPlayer"));
    assertEquals("W", fake.sent.get(1).getString("initialPlayer"));
    assertEquals(20, fake.sent.get(1).getInt("maxVisits"));
    assertEquals(
        "BLACK",
        fake.sent.get(0).getJSONObject("overrideSettings").getString("reportAnalysisWinratesAs"));
    KataGoJudge.Answer a = answers.get(0);
    assertEquals(KataGoJudge.point("R17", N, N), a.moves.get(0).point);
    assertEquals(KataGoJudge.PASS, a.moves.get(1).point);
    assertEquals(0.7, a.blackWinrate, 1e-9);
  }

  @Test
  void coordinatesFollowGtpWithoutTheLetterI() {
    assertEquals("A19", KataGoJudge.coordinate(0, 0, N));
    assertEquals("J10", KataGoJudge.coordinate(8, 9, N));
    assertEquals("T1", KataGoJudge.coordinate(18, 18, N));
    assertEquals(9 * N + 8, KataGoJudge.point("J10", N, N));
    assertEquals(18 * N + 18, KataGoJudge.point("t1", N, N));
  }

  @Test
  void theFrameStaysTwoLinesAwayFromTheProblemAndKeepsItAsDrawn() {
    byte[] stones = corner();
    TsumegoJudge.Problem p = new TsumegoJudge.Problem(stones, N, N, TsumegoPosition.BLACK);
    byte[] framed = p.framed().stones;
    for (int y = 0; y < N; y++) {
      for (int x = 0; x < N; x++) {
        int i = y * N + x;
        boolean nearProblem = x >= 15 - 2 && y <= 2 + 2;
        if (nearProblem) {
          assertEquals(stones[i], framed[i], "problem area changed at " + x + "," + y);
        }
      }
    }
    // Both colours own a living area outside.
    int black = 0, white = 0;
    for (byte b : framed) {
      black += b == TsumegoPosition.BLACK ? 1 : 0;
      white += b == TsumegoPosition.WHITE ? 1 : 0;
    }
    assertTrue(black > 100 && white > 100, black + " / " + white);
  }

  @Test
  void theFrameLeavesEyesInBothAreasAndNoStoneInAtari() {
    TsumegoJudge.Problem p = new TsumegoJudge.Problem(corner(), N, N, TsumegoPosition.WHITE);
    byte[] f = p.framed().stones;
    byte[] region = p.region();
    for (int y = 0; y < N; y++) {
      for (int x = 0; x < N; x++) {
        int i = y * N + x;
        if (region[i] != TsumegoFrame.OUTSIDE || f[i] == TsumegoPosition.EMPTY) {
          continue;
        }
        // Every frame stone has an empty neighbour somewhere in its block: walk the block.
        assertTrue(
            blockHasTwoLiberties(f, x, y), "frame block without two liberties at " + x + "," + y);
      }
    }
  }

  private static boolean blockHasTwoLiberties(byte[] f, int x0, int y0) {
    byte c = f[y0 * N + x0];
    boolean[] seen = new boolean[N * N];
    boolean[] lib = new boolean[N * N];
    Deque<Integer> stack = new ArrayDeque<>();
    stack.push(y0 * N + x0);
    seen[y0 * N + x0] = true;
    int libs = 0;
    while (!stack.isEmpty()) {
      int p = stack.pop();
      int x = p % N, y = p / N;
      int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      for (int[] s : d) {
        int nx = x + s[0], ny = y + s[1];
        if (nx < 0 || ny < 0 || nx >= N || ny >= N) {
          continue;
        }
        int q = ny * N + nx;
        if (f[q] == TsumegoPosition.EMPTY && !lib[q]) {
          lib[q] = true;
          libs++;
        } else if (f[q] == c && !seen[q]) {
          seen[q] = true;
          stack.push(q);
        }
      }
    }
    return libs >= 2;
  }

  @Test
  void lifeIsTheDefendersMeanOwnershipFromItsOwnSide() throws IOException {
    FakeEngine fake = new FakeEngine();
    TsumegoJudge judge = new TsumegoJudge(new KataGoJudge(fake));
    TsumegoJudge.Problem blackAttacks =
        new TsumegoJudge.Problem(corner(), N, N, TsumegoPosition.BLACK);
    TsumegoJudge.Problem whiteAttacks =
        new TsumegoJudge.Problem(corner(), N, N, TsumegoPosition.WHITE);
    List<TsumegoJudge.Status> s =
        judge.status(List.of(blackAttacks, whiteAttacks), TsumegoPosition.BLACK, 50);
    // Ownership +0.8 everywhere: Black's stones live, so the white defender is dead.
    assertEquals(-0.8, s.get(0).life, 1e-6);
    assertEquals(0.8, s.get(1).life, 1e-6);
    assertEquals(KataGoJudge.point("R17", N, N), s.get(0).bestMove());
  }

  @Test
  void eachFirstMoveIsSearchedOnItsOwn() throws IOException {
    FakeEngine fake = new FakeEngine();
    TsumegoJudge judge = new TsumegoJudge(new KataGoJudge(fake));
    TsumegoJudge.Problem p = new TsumegoJudge.Problem(corner(), N, N, TsumegoPosition.BLACK);
    int a = 0 * N + 17;
    int b = 0 * N + 18;
    judge.statusAfter(p, TsumegoPosition.BLACK, new int[] {a, b, KataGoJudge.PASS}, 100);
    assertEquals(3, fake.sent.size());
    JSONObject allow = fake.sent.get(1).getJSONArray("allowMoves").getJSONObject(0);
    assertEquals("B", allow.getString("player"));
    assertEquals(1, allow.getInt("untilDepth"));
    assertEquals("T19", allow.getJSONArray("moves").getString(0));
    assertEquals(
        "pass",
        fake.sent
            .get(2)
            .getJSONArray("allowMoves")
            .getJSONObject(0)
            .getJSONArray("moves")
            .getString(0));
    assertFalse(fake.sent.get(0).getJSONArray("initialStones").isEmpty());
  }

  @Test
  void aLineIsPlayedAlternatelyBeforeTheSearchedMove() throws IOException {
    FakeEngine fake = new FakeEngine();
    TsumegoJudge judge = new TsumegoJudge(new KataGoJudge(fake));
    TsumegoJudge.Problem p = new TsumegoJudge.Problem(corner(), N, N, TsumegoPosition.BLACK);
    int a = 0 * N + 17;
    int b = 0 * N + 18;
    judge.statusAfter(
        p, TsumegoPosition.BLACK, new int[] {a, KataGoJudge.PASS}, new int[] {b}, 100);
    JSONObject q = fake.sent.get(0);
    JSONArray moves = q.getJSONArray("moves");
    assertEquals("[\"B\",\"S19\"]", moves.getJSONArray(0).toString());
    assertEquals("[\"W\",\"pass\"]", moves.getJSONArray(1).toString());
    JSONObject allow = q.getJSONArray("allowMoves").getJSONObject(0);
    assertEquals("B", allow.getString("player"), "after two moves Black is to play again");
    assertEquals("T19", allow.getJSONArray("moves").getString(0));
    judge.statusAt(p, TsumegoPosition.BLACK, new int[] {a}, 100);
    assertEquals(1, fake.sent.get(1).getJSONArray("moves").length());
    assertFalse(fake.sent.get(1).has("allowMoves"));
  }

  @Test
  void anEngineErrorOrExitIsReported() {
    KataGoJudge.Link dead =
        new KataGoJudge.Link() {
          @Override
          public void send(String line) {}

          @Override
          public String receive() {
            return null;
          }

          @Override
          public void close() {}
        };
    KataGoJudge engine = new KataGoJudge(dead);
    assertThrows(
        IOException.class,
        () ->
            engine.ask(
                List.of(
                    new KataGoJudge.Query(new byte[N * N], N, N, 0, TsumegoPosition.BLACK, 1))));
    Deque<String> lines = new ArrayDeque<>();
    KataGoJudge failing =
        new KataGoJudge(
            new KataGoJudge.Link() {
              @Override
              public void send(String line) {
                lines.add(
                    new JSONObject()
                        .put("id", new JSONObject(line).getString("id"))
                        .put("error", "bad")
                        .toString());
              }

              @Override
              public String receive() {
                return lines.poll();
              }

              @Override
              public void close() {}
            });
    assertThrows(
        IOException.class,
        () ->
            failing.ask(
                List.of(
                    new KataGoJudge.Query(new byte[N * N], N, N, 0, TsumegoPosition.BLACK, 1))));
  }

  @Test
  void aBigBatchKeepsFewQueriesInFlightAndSkipsWarnings() throws IOException {
    Deque<String> lines = new ArrayDeque<>();
    int[] outstanding = {0, 0};
    KataGoJudge engine =
        new KataGoJudge(
            new KataGoJudge.Link() {
              @Override
              public void send(String line) {
                outstanding[0]++;
                outstanding[1] = Math.max(outstanding[1], outstanding[0]);
                String id = new JSONObject(line).getString("id");
                JSONArray own = new JSONArray();
                JSONArray policy = new JSONArray();
                for (int i = 0; i < N * N; i++) {
                  own.put(0.5);
                  policy.put(i == 3 ? 0.9 : -1);
                }
                policy.put(0.1);
                lines.add(
                    new JSONObject()
                        .put("id", id)
                        .put("field", "x")
                        .put("warning", "unused")
                        .toString());
                lines.add(
                    new JSONObject()
                        .put("id", id)
                        .put("ownership", own)
                        .put("policy", policy)
                        .put("moveInfos", new JSONArray())
                        .toString());
              }

              @Override
              public String receive() {
                String line = lines.poll();
                if (line != null && !line.contains("warning")) {
                  outstanding[0]--;
                }
                return line;
              }

              @Override
              public void close() {}
            });
    List<KataGoJudge.Query> qs = new ArrayList<>();
    for (int i = 0; i < 100; i++) {
      qs.add(
          new KataGoJudge.Query(new byte[N * N], N, N, 0, TsumegoPosition.BLACK, 1).withPolicy());
    }
    List<KataGoJudge.Answer> answers = engine.ask(qs);
    assertEquals(100, answers.size());
    assertTrue(outstanding[1] <= KataGoJudge.IN_FLIGHT, "in flight: " + outstanding[1]);
    assertEquals(0.9f, answers.get(99).policy[3], 1e-6);
    assertEquals(N * N + 1, answers.get(0).policy.length);
  }

  @Test
  void komiMakesALivingDefenderWinAndADeadOneLose() {
    TsumegoJudge.Problem whiteDefends =
        new TsumegoJudge.Problem(corner(), N, N, TsumegoPosition.BLACK);
    byte[] swapped = corner();
    for (int i = 0; i < swapped.length; i++) {
      swapped[i] = swapped[i] == TsumegoPosition.EMPTY ? swapped[i] : (byte) (3 - swapped[i]);
    }
    TsumegoJudge.Problem blackDefends =
        new TsumegoJudge.Problem(swapped, N, N, TsumegoPosition.WHITE);
    TsumegoFrame.Framed white = whiteDefends.framed();
    TsumegoFrame.Framed black = blackDefends.framed();
    // The frame is the same with colours swapped, so the komi is too, negated.
    assertEquals(white.komi, -black.komi, 1e-9);
    // Black owns the frame's half and the region except what White keeps alive: White needs that
    // much komi, so with the region worth about 40 points it is far from the frame's balance alone.
    int region = 0;
    for (byte c : whiteDefends.region()) {
      if (c != TsumegoFrame.OUTSIDE) {
        region++;
      }
    }
    int room = TsumegoFrame.room(whiteDefends.region(), N, N, TsumegoPosition.BLACK);
    int balance = 0;
    for (int i = 0; i < white.stones.length; i++) {
      if (whiteDefends.region()[i] == TsumegoFrame.OUTSIDE) {
        balance += areaOf(white.stones, i) == TsumegoPosition.BLACK ? 1 : -1;
      }
    }
    double kept = Math.min(region / 2, Math.round(TsumegoFrame.KEPT_SHARE * room));
    assertEquals(balance + region - kept, white.komi, 1e-9);
  }

  @Test
  void theDefenderGetsItsShareOfTheRegionAsFrameAreaSoKomiStaysNearZero() {
    // KataGo judges best near an ordinary komi; the old split left 70-150 points of komi.
    for (byte attacker : new byte[] {TsumegoPosition.BLACK, TsumegoPosition.WHITE}) {
      for (boolean kill : new boolean[] {true, false}) {
        assertTrue(
            Math.abs(new TsumegoJudge.Problem(corner(), N, N, attacker).framed().komi) <= 1,
            "plain frame");
        assertTrue(
            Math.abs(TsumegoJudge.Problem.strict(corner(), N, N, attacker, 2, kill).framed().komi)
                <= 1,
            "frame with threats");
      }
    }
  }

  @Test
  void threatBlocksAreKoThreatsForTheDefenderThatTheAttackerMustAnswer() {
    TsumegoJudge.Problem p =
        TsumegoJudge.Problem.strict(corner(), N, N, TsumegoPosition.BLACK, 2, true);
    TsumegoFrame.Framed f = p.framed();
    assertEquals(TsumegoFrame.THREATS, f.threatBlocks.length);
    for (int[] block : f.threatBlocks) {
      assertBlock(f.stones, block, TsumegoPosition.BLACK, p.region());
    }
    // Living, the defender gets the blocks of its own colour in the attacker's area instead.
    TsumegoJudge.Problem live =
        TsumegoJudge.Problem.strict(corner(), N, N, TsumegoPosition.BLACK, 2, false);
    for (int[] block : live.framed().threatBlocks) {
      assertBlock(live.framed().stones, block, TsumegoPosition.WHITE, live.region());
    }
    assertEquals(
        0,
        new TsumegoJudge.Problem(corner(), N, N, TsumegoPosition.BLACK)
            .framed()
            .threatBlocks
            .length);
  }

  /**
   * One chain of {@code colour} outside the region whose only liberties are a straight four, with
   * the other colour or the edge all around: it lives, and a stone inside the four threatens it.
   */
  private static void assertBlock(byte[] f, int[] block, byte colour, byte[] region) {
    Set<Integer> stones = new HashSet<>();
    for (int q : block) {
      assertEquals(colour, f[q]);
      assertEquals(TsumegoFrame.OUTSIDE, region[q]);
      stones.add(q);
    }
    Set<Integer> liberties = new TreeSet<>();
    Set<Integer> reached = new HashSet<>();
    Deque<Integer> stack = new ArrayDeque<>(List.of(block[0]));
    reached.add(block[0]);
    while (!stack.isEmpty()) {
      int q = stack.pop();
      for (int n : ShapeMiner.neighbours(q)) {
        if (f[n] == TsumegoPosition.EMPTY) {
          liberties.add(n);
        } else if (f[n] == colour) {
          assertTrue(stones.contains(n), "the block touches other stones of its colour at " + n);
          if (reached.add(n)) {
            stack.push(n);
          }
        }
      }
    }
    assertEquals(stones, reached, "one chain");
    assertEquals(4, liberties.size(), "only the four inside");
    Integer[] four = liberties.toArray(new Integer[0]);
    int step = four[1] - four[0];
    assertTrue(step == 1 || step == N, "a straight line");
    for (int i = 1; i < 4; i++) {
      assertEquals(step, four[i] - four[i - 1], "a straight line");
    }
  }

  @Test
  void theFrameGivesAsManyKoThreatsAsAsked() {
    for (int threats = 0; threats <= TsumegoFrame.THREATS; threats++) {
      TsumegoJudge.Problem p =
          TsumegoJudge.Problem.strict(corner(), N, N, TsumegoPosition.BLACK, 4, true, threats);
      assertEquals(threats, p.framed().threatBlocks.length);
      assertTrue(Math.abs(p.framed().komi) <= 1, "komi " + p.framed().komi);
    }
  }

  @Test
  void aKillThatGivesUpAThreatBlockIsNoKill() {
    TsumegoJudge.Problem p =
        TsumegoJudge.Problem.strict(corner(), N, N, TsumegoPosition.BLACK, 2, true);
    float[] own = new float[N * N];
    Arrays.fill(own, 0.9f); // Black owns everything: the white group is dead.
    KataGoJudge.Answer dead = new KataGoJudge.Answer(own, 0.9, List.of(), new float[0]);
    assertEquals(-0.9, TsumegoJudge.life(p, dead), 1e-6);
    float[] lostBlock = own.clone();
    for (int q : p.framed().threatBlocks[1]) {
      lostBlock[q] = -0.8f; // White took a block to win a ko.
    }
    KataGoJudge.Answer traded = new KataGoJudge.Answer(lostBlock, 0.9, List.of(), new float[0]);
    assertEquals(0.8, TsumegoJudge.life(p, traded), 1e-6);
    // Without threats the same ownership is a plain kill.
    TsumegoJudge.Problem plain = new TsumegoJudge.Problem(corner(), N, N, TsumegoPosition.BLACK);
    assertEquals(-0.9, TsumegoJudge.life(plain, traded), 1e-6);
  }

  /** The colour a frame point counts for: its stone, or an eye's surrounding colour. */
  private static byte areaOf(byte[] stones, int i) {
    if (stones[i] != TsumegoPosition.EMPTY) {
      return stones[i];
    }
    int x = i % N;
    int y = i / N;
    return x + 1 < N ? stones[i + 1] : stones[i - 1];
  }
}
