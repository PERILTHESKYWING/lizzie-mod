package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class ShapeRemixTest {
  private static final int N = 19;
  private static final byte B = TsumegoPosition.BLACK;
  private static final byte W = TsumegoPosition.WHITE;

  /** White shut in a 5x5 corner by a black wall: three white stones, 22 empty points inside. */
  private static byte[] sample() {
    byte[] b = new byte[N * N];
    for (int i = 0; i <= 5; i++) {
      b[5 * N + i] = B;
      b[i * N + 5] = B;
    }
    b[N + 1] = W;
    b[N + 2] = W;
    b[2 * N + 1] = W;
    return b;
  }

  /** An engine whose raw network sees White dead with Black to move and {@code whiteFirst}. */
  private static KataGoJudge engine(double whiteFirst) {
    return new KataGoJudge(
        new KataGoJudge.Link() {
          final Deque<String> replies = new ArrayDeque<>();

          @Override
          public void send(String line) {
            JSONObject q = new JSONObject(line);
            double whiteLife = q.getString("initialPlayer").equals("B") ? -0.9 : whiteFirst;
            JSONArray own = new JSONArray();
            JSONArray policy = new JSONArray();
            for (int i = 0; i < N * N; i++) {
              own.put(-whiteLife);
              policy.put(1.0 / (N * N));
            }
            policy.put(0.0);
            replies.add(
                new JSONObject()
                    .put("id", q.getString("id"))
                    .put("ownership", own)
                    .put("policy", policy)
                    .put(
                        "moveInfos",
                        new JSONArray()
                            .put(
                                new JSONObject()
                                    .put("move", "pass")
                                    .put("visits", 1)
                                    .put("winrate", 0.5)
                                    .put("pv", new JSONArray().put("pass"))))
                    .toString());
          }

          @Override
          public String receive() {
            return replies.poll();
          }

          @Override
          public void close() {}
        });
  }

  @Test
  void aSampleWithOneColourShutInAndRoomEnoughIsASeed() {
    List<ShapeRemix.Seed> seeds = ShapeRemix.seeds(List.of(sample()), 18);
    assertEquals(1, seeds.size());
    assertEquals(B, seeds.get(0).attacker);
    assertTrue(ShapeRemix.seeds(List.of(sample()), 23).isEmpty(), "22 empty points inside");
    // Two wall stones gone: White walks out, so the sample is no problem shape.
    byte[] open = sample();
    open[2 * N + 5] = TsumegoPosition.EMPTY;
    open[3 * N + 5] = TsumegoPosition.EMPTY;
    assertTrue(ShapeRemix.seeds(List.of(open), 18).isEmpty());
  }

  @Test
  void everyVariantChangesTheSampleInsideAndKeepsTheDefenderAShutInGroup() {
    ShapeRemix.Seed seed = ShapeRemix.seeds(List.of(sample()), 18).get(0);
    ShapeRemix remix = new ShapeRemix(engine(0.9), new Random(7));
    Set<String> different = new HashSet<>();
    for (int i = 0; i < 600; i++) {
      byte[] v = remix.variant(seed, 1 + i % ShapeRemix.MAX_EDITS);
      if (v == null) {
        continue;
      }
      different.add(Arrays.toString(v));
      assertFalse(Arrays.equals(v, seed.stones));
      assertTrue(TrapHunt.enclosed(v, W));
      assertTrue(ShapeMiner.compact(v, W));
      assertTrue(ShapeMiner.count(v, W, null) >= ShapeRemix.MIN_DEFENDER_STONES);
      for (int p = 0; p < v.length; p++) {
        if (v[p] != seed.stones[p]) {
          assertTrue(p % N <= 5 && p / N <= 5, "changes stay at the room and its wall: " + p);
        }
      }
    }
    assertTrue(different.size() > 100, "variants: " + different.size());
  }

  @Test
  void aStoneThatWouldCaptureOrHaveNoLibertyIsNotPut() {
    byte[] b = new byte[N * N];
    b[0] = W;
    b[1] = B;
    byte[] before = b.clone();
    assertFalse(ShapeRemix.quietly(b, N, B), "captures the white stone in the corner");
    assertArrayEquals(before, b);
    b[0] = TsumegoPosition.EMPTY;
    b[N] = B;
    before = b.clone();
    assertFalse(ShapeRemix.quietly(b, 0, W), "no liberty");
    assertArrayEquals(before, b);
    assertTrue(ShapeRemix.quietly(b, 2, W));
    assertEquals(W, b[2]);
  }

  @Test
  void keepsTheVariantsTheRawNetworkThinksUnsettledWithTheirSampleAsOrigin() throws IOException {
    List<ShapeRemix.Seed> seeds = ShapeRemix.seeds(List.of(sample()), 18);
    List<ShapeMiner.Position> unsettled =
        new ShapeRemix(engine(0.9), new Random(3)).remix(seeds, 20);
    assertEquals(20, unsettled.size());
    Set<String> boards = new HashSet<>();
    for (ShapeMiner.Position p : unsettled) {
      assertTrue(boards.add(Arrays.toString(p.stones)), "each variant once");
      assertSame(seeds.get(0).stones, p.origin);
      assertEquals(B, p.attacker);
    }
    // White dies whoever moves first: nothing to solve.
    assertTrue(new ShapeRemix(engine(-0.9), new Random(3)).remix(seeds, 20).isEmpty());
  }
}
