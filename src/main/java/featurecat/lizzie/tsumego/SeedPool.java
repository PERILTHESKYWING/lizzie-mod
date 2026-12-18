package featurecat.lizzie.tsumego;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The shapes a remixing hunt changes, and what it has learned about them while running. XIAO
 * (2026-12-17): a person makes a 5d problem in at most three tries at a shape, because they see
 * which shapes have something in them and keep working on those. The hunt looked at every variant
 * once and drew the next from any sample alike. Here a variant that showed a tesuji (a working move
 * the 5d instinct does not play, or more) is kept as a shape of its own to change further, and a
 * sample is drawn more often the more often its variants show one. Once a kept shape gives a
 * problem it is retired.
 */
final class SeedPool {
  /** Who moves first decides the defender's fate. */
  static final int DECIDES = 1;

  /** The longer search agrees ({@link TrapHunt}'s finish). */
  static final int UNSETTLED = 2;

  /** A working move the 5d instinct does not play, or a natural start with a hidden key move. */
  static final int ANSWERED = 3;

  /** That move is the only answer, as drawn or after edits. */
  static final int UNIQUE = 4;

  /** Confirmed by a longer search and as drawn. */
  static final int CONFIRMED = 5;

  /** A near miss: a problem dropped only for its main line. */
  static final int NEAR = 6;

  /** A problem. */
  static final int FOUND = 7;

  /** The level from which a shape is kept to change further. */
  static final int PROMISING = ANSWERED;

  /** Shapes kept per sample at most; a further one replaces the nearest to a start. */
  static final int MAX_KEPT = 8;

  /** One sample and the shapes kept from its variants. */
  private static final class Family {
    final ShapeRemix.Seed sample;
    final List<ShapeRemix.Seed> kept = new ArrayList<>();
    final Set<String> keys = new HashSet<>();
    long judged;
    long promising;

    Family(ShapeRemix.Seed sample) {
      this.sample = sample;
    }

    double weight() {
      return (promising + 1.0) / (judged + 2.0);
    }
  }

  /**
   * Positions judged, by whether they were made from a sample (0) or a kept shape (1), and how far
   * they got: [kind][level], for the hunt's report.
   */
  private final long[][] outcomes = new long[2][FOUND + 1];

  private final List<Family> families = new ArrayList<>();
  private final Map<byte[], Family> byOrigin = new IdentityHashMap<>();

  SeedPool(List<ShapeRemix.Seed> samples) {
    for (ShapeRemix.Seed s : samples) {
      Family f = new Family(s);
      families.add(f);
      byOrigin.put(s.origin, f);
    }
  }

  boolean isEmpty() {
    return families.isEmpty();
  }

  /**
   * A shape to change: a sample drawn by the share of its judged variants that showed a tesuji
   * ((promising + 1) / (judged + 2), so an untried sample counts as half), then the sample itself
   * or one of its kept shapes, the further one got the likelier (a sample counts as {@link
   * #PROMISING}).
   */
  synchronized ShapeRemix.Seed pick(Random random) {
    double total = 0;
    for (Family f : families) {
      total += f.weight();
    }
    double r = random.nextDouble() * total;
    Family chosen = families.get(families.size() - 1);
    for (Family f : families) {
      r -= f.weight();
      if (r < 0) {
        chosen = f;
        break;
      }
    }
    int sum = PROMISING + 1;
    for (ShapeRemix.Seed s : chosen.kept) {
      sum += s.level + 1;
    }
    int k = random.nextInt(sum) - (PROMISING + 1);
    for (ShapeRemix.Seed s : chosen.kept) {
      if (k >= 0 && k < s.level + 1) {
        return s;
      }
      k -= s.level + 1;
    }
    return chosen.sample;
  }

  /**
   * How far the hunt got with a position made from one of these shapes, and the shape it got there
   * with (the edited one for a near miss). Positions from elsewhere, or from samples set before,
   * are ignored.
   */
  synchronized void reached(ShapeMiner.Position m, byte[] shape, int level) {
    Family f = m.origin == null ? null : byOrigin.get(m.origin);
    if (f == null) {
      return;
    }
    f.judged++;
    outcomes[m.parentLevel() > 0 ? 1 : 0][Math.max(0, Math.min(FOUND, level))]++;
    if (level < PROMISING) {
      return;
    }
    f.promising++;
    if (level >= FOUND) {
      // A problem's changes would mostly be the same problem again (XIAO: the same tesuji with
      // another outside is no new problem), and so would more changes of the shape it came from.
      f.kept.remove(m.parent);
      return;
    }
    byte defender = (byte) (3 - m.attacker);
    String key = Arrays.toString(shape);
    if (f.keys.contains(key) || Arrays.equals(shape, f.sample.stones)) {
      return;
    }
    boolean[] room = ShapeMiner.shutIn(shape, defender);
    if (room == null || !TrapHunt.enclosed(shape, defender)) {
      return;
    }
    if (f.kept.size() >= MAX_KEPT) {
      ShapeRemix.Seed least =
          f.kept.stream().min(Comparator.comparingInt(s -> s.level)).orElseThrow();
      if (least.level > level) {
        return;
      }
      f.kept.remove(least);
      f.keys.remove(Arrays.toString(least.stones));
    }
    f.keys.add(key);
    f.kept.add(new ShapeRemix.Seed(shape.clone(), m.attacker, room, f.sample.origin, level));
  }

  /**
   * For the hunt's report: how far variants of the samples and of the kept shapes got (judged, then
   * at least {@link #PROMISING}, {@link #UNIQUE}, {@link #CONFIRMED}, {@link #NEAR}, found), and
   * the shapes kept.
   */
  synchronized String describe() {
    int tried = 0;
    int kept = 0;
    for (Family f : families) {
      tried += f.judged > 0 ? 1 : 0;
      kept += f.kept.size();
    }
    return String.format(
        "variants of samples %s, of kept shapes %s; samples tried %d of %d, shapes kept %d",
        reach(outcomes[0]), reach(outcomes[1]), tried, families.size(), kept);
  }

  /** Positions judged / reaching each of the levels that matter, e.g. {@code 120/14/6/3/1/0}. */
  private static String reach(long[] byLevel) {
    StringBuilder out = new StringBuilder();
    for (int from : new int[] {0, PROMISING, UNIQUE, CONFIRMED, NEAR, FOUND}) {
      long n = 0;
      for (int l = from; l < byLevel.length; l++) {
        n += byLevel[l];
      }
      out.append(out.length() == 0 ? "" : "/").append(n);
    }
    return out.toString();
  }
}
