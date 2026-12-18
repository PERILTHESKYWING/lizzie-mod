package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;

/**
 * Searches whose verdict stays open, searched again with more visits. A search's ownership mixes
 * every line it tried, so in a hard position a kill found late reads as neither dead nor alive: on
 * the CPU, 61 of 136 of XIAO's real 5D-7D problems stayed open on one side at 400 visits and many
 * settled with 4 or 16 times the visits, and on the GPU 15 of the first 44 looked settled. The hunt
 * dropped every such position, so it kept only what a short search reads, which is what humans read
 * too. Reading further where the verdict is open keeps the hard ones.
 */
final class DeeperSearch {
  /** Multiples of the first search's visits tried, in order, while a verdict stays open. */
  static final int[] FACTORS = {4, 16};

  private DeeperSearch() {}

  /** Neither clearly dead nor clearly alive. */
  static boolean open(double life) {
    return Math.abs(life) <= TrapHunt.CLEAR;
  }

  /**
   * Searches again each query that {@code stillOpen} picks, with {@code visits} times each of
   * {@link #FACTORS} up to {@code maxVisits}, and updates {@code life} in place with the defender's
   * life it reads. {@code ask} makes query {@code i} for a number of visits.
   *
   * @return how many searches were repeated
   */
  static int settle(
      KataGoJudge engine,
      List<TsumegoJudge.Problem> problems,
      IntFunction<IntFunction<KataGoJudge.Query>> ask,
      double[] life,
      int visits,
      int maxVisits,
      IntPredicate stillOpen)
      throws IOException {
    int repeated = 0;
    for (int factor : FACTORS) {
      int deeper = visits * factor;
      if (deeper > maxVisits) {
        break;
      }
      List<Integer> which = new ArrayList<>();
      for (int i = 0; i < life.length; i++) {
        if (stillOpen.test(i)) {
          which.add(i);
        }
      }
      if (which.isEmpty()) {
        break;
      }
      List<KataGoJudge.Query> queries = new ArrayList<>();
      for (int i : which) {
        queries.add(ask.apply(i).apply(deeper));
      }
      List<KataGoJudge.Answer> answers = engine.ask(queries);
      for (int j = 0; j < which.size(); j++) {
        int i = which.get(j);
        life[i] = TsumegoJudge.life(problems.get(i), answers.get(j));
      }
      repeated += which.size();
    }
    return repeated;
  }

  /**
   * Whether side {@code i} of a pair of searches (even: the attacker first, odd: the defender
   * first) is open while its partner does not already settle the position: a defender that lives
   * with the attacker first, or dies with itself first, needs no deeper look at the other side.
   */
  static boolean pairOpen(double[] life, int i) {
    if (!open(life[i])) {
      return false;
    }
    double partner = life[i ^ 1];
    return i % 2 == 0 ? partner > -TrapHunt.CLEAR : partner < TrapHunt.CLEAR;
  }
}
