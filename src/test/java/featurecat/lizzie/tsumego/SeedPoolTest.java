package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SeedPoolTest {
  private static final int N = 19;
  private static final byte B = TsumegoPosition.BLACK;
  private static final byte W = TsumegoPosition.WHITE;

  /** White shut in a 5x5 corner by a black wall, with {@code extra} more white stones inside. */
  private static byte[] sample(int extra) {
    byte[] b = new byte[N * N];
    for (int i = 0; i <= 5; i++) {
      b[5 * N + i] = B;
      b[i * N + 5] = B;
    }
    b[N + 1] = W;
    b[N + 2] = W;
    b[2 * N + 1] = W;
    for (int i = 0; i < extra; i++) {
      b[N + 3 + i] = W;
    }
    return b;
  }

  private static List<ShapeRemix.Seed> seeds(int count) {
    List<byte[]> samples = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      samples.add(sample(i));
    }
    return ShapeRemix.seeds(samples, 15);
  }

  /** A variant of a seed: one more white stone inside. */
  private static ShapeMiner.Position variant(ShapeRemix.Seed s, int at) {
    byte[] b = s.stones.clone();
    b[at] = W;
    return new ShapeMiner.Position(b, s.attacker, s.origin, s);
  }

  @Test
  void aSampleWhoseVariantsShowATesujiIsDrawnMoreOften() {
    List<ShapeRemix.Seed> seeds = seeds(2);
    assertEquals(2, seeds.size());
    SeedPool pool = new SeedPool(seeds);
    for (int i = 0; i < 20; i++) {
      // The first sample's variants are all settled; the second's keep showing a tesuji, from the
      // same shape, so nothing more is kept.
      pool.reached(variant(seeds.get(0), 3 * N + 3), seeds.get(0).stones, 0);
      pool.reached(variant(seeds.get(1), 3 * N + 3), seeds.get(1).stones, SeedPool.ANSWERED);
    }
    Map<byte[], Integer> drawn = new HashMap<>();
    Random random = new Random(5);
    for (int i = 0; i < 2000; i++) {
      drawn.merge(pool.pick(random).origin, 1, Integer::sum);
    }
    int settled = drawn.getOrDefault(seeds.get(0).origin, 0);
    int fertile = drawn.getOrDefault(seeds.get(1).origin, 0);
    // (0 + 1) / (20 + 2) against (20 + 1) / (20 + 2): about 21 times as often.
    assertTrue(fertile > 15 * settled, fertile + " against " + settled);
    assertTrue(settled > 0, "an unlucky sample still gets a look now and then");
  }

  @Test
  void aVariantThatShowedATesujiIsKeptAndChangedFurtherWithItsSampleAsOrigin() {
    ShapeRemix.Seed seed = seeds(1).get(0);
    SeedPool pool = new SeedPool(List.of(seed));
    ShapeMiner.Position settled = variant(seed, 3 * N + 2);
    pool.reached(settled, settled.stones, SeedPool.UNSETTLED);
    ShapeMiner.Position promising = variant(seed, 3 * N + 3);
    pool.reached(promising, promising.stones, SeedPool.UNIQUE);
    Random random = new Random(1);
    int kept = 0;
    for (int i = 0; i < 400; i++) {
      ShapeRemix.Seed s = pool.pick(random);
      assertSame(seed.origin, s.origin);
      if (s.level > 0) {
        kept++;
        assertEquals(SeedPool.UNIQUE, s.level);
        assertEquals(W, s.stones[3 * N + 3]);
        assertEquals(TsumegoPosition.EMPTY, s.stones[3 * N + 2], "the settled one is not kept");
      }
    }
    // The sample counts as 4, the unique shape as 5.
    assertTrue(kept > 150 && kept < 280, "kept shape drawn " + kept + " of 400");
    List<ShapeMiner.Position> variants = new ShapeRemix(new Random(2)).remix(pool, 40);
    assertTrue(variants.stream().anyMatch(p -> p.parentLevel() == SeedPool.UNIQUE));
    for (ShapeMiner.Position p : variants) {
      assertSame(seed.origin, p.origin, "the copy rule still compares with the sample");
    }
    assertTrue(pool.describe().contains("shapes kept 1"), pool.describe());
  }

  @Test
  void keepsTheFurthestShapesAndOnlyOnesStillShutIn() {
    ShapeRemix.Seed seed = seeds(1).get(0);
    SeedPool pool = new SeedPool(List.of(seed));
    byte[] open = seed.stones.clone();
    open[2 * N + 5] = TsumegoPosition.EMPTY;
    open[3 * N + 5] = TsumegoPosition.EMPTY;
    pool.reached(variant(seed, 3 * N + 3), open, SeedPool.CONFIRMED);
    assertTrue(pool.describe().contains("shapes kept 0"), "White walks out: " + pool.describe());
    int[] inside = {3 * N + 1, 3 * N + 2, 3 * N + 3, 4 * N + 1, 4 * N + 2, 4 * N + 3, 2 * N + 3};
    for (int i = 0; i < inside.length; i++) {
      ShapeMiner.Position p = variant(seed, inside[i]);
      pool.reached(p, p.stones, i == 0 ? SeedPool.NEAR : SeedPool.ANSWERED);
    }
    ShapeMiner.Position again = variant(seed, inside[1]);
    pool.reached(again, again.stones, SeedPool.ANSWERED);
    assertTrue(pool.describe().contains("shapes kept 7"), "once each: " + pool.describe());
    for (int at : new int[] {2 * N + 4, 3 * N + 4}) {
      ShapeMiner.Position p = variant(seed, at);
      pool.reached(p, p.stones, SeedPool.UNIQUE);
    }
    assertTrue(pool.describe().contains("shapes kept " + SeedPool.MAX_KEPT), pool.describe());
    // The near miss stays; one of the answered shapes made way.
    Random random = new Random(4);
    boolean near = false;
    int unique = 0;
    for (int i = 0; i < 3000; i++) {
      ShapeRemix.Seed s = pool.pick(random);
      near |= s.level == SeedPool.NEAR;
      unique += s.level == SeedPool.UNIQUE && s.stones[3 * N + 4] == W ? 1 : 0;
    }
    assertTrue(near);
    assertTrue(unique > 0);
  }

  @Test
  void aKeptShapeThatGaveAProblemIsRetiredAndTheProblemIsNotKept() {
    ShapeRemix.Seed seed = seeds(1).get(0);
    SeedPool pool = new SeedPool(List.of(seed));
    ShapeMiner.Position near = variant(seed, 3 * N + 3);
    pool.reached(near, near.stones, SeedPool.NEAR);
    ShapeRemix.Seed kept = null;
    Random random = new Random(6);
    while (kept == null) {
      ShapeRemix.Seed s = pool.pick(random);
      kept = s.level == SeedPool.NEAR ? s : null;
    }
    ShapeMiner.Position problem = variant(kept, 4 * N + 2);
    pool.reached(problem, problem.stones, SeedPool.FOUND);
    ShapeMiner.Position again = variant(seed, 3 * N + 3);
    pool.reached(again, again.stones, SeedPool.NEAR);
    assertTrue(pool.describe().endsWith("shapes kept 0"), pool.describe());
  }

  @Test
  void countsHowFarVariantsOfSamplesAndOfKeptShapesGot() {
    ShapeRemix.Seed seed = seeds(1).get(0);
    SeedPool pool = new SeedPool(List.of(seed));
    pool.reached(variant(seed, 3 * N + 3), seed.stones, 0);
    pool.reached(variant(seed, 3 * N + 2), seed.stones, SeedPool.CONFIRMED);
    ShapeRemix.Seed near =
        new ShapeRemix.Seed(seed.stones, seed.attacker, seed.room, seed.origin, SeedPool.NEAR);
    ShapeMiner.Position fromKept =
        new ShapeMiner.Position(seed.stones, seed.attacker, seed.origin, near);
    pool.reached(fromKept, seed.stones, SeedPool.FOUND);
    // Made from samples set before, or played anew: not this pool's.
    pool.reached(new ShapeMiner.Position(seed.stones.clone(), B, sample(0)), seed.stones, 7);
    pool.reached(new ShapeMiner.Position(seed.stones, B), seed.stones, 7);
    assertTrue(
        pool.describe().startsWith("variants of samples 2/1/1/1/0/0, of kept shapes 1/1/1/1/1/1;"),
        pool.describe());
    assertTrue(pool.describe().contains("samples tried 1 of 1"), pool.describe());
  }
}
