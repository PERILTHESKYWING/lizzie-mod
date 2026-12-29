package featurecat.lizzie.boss;

import featurecat.lizzie.study.StudyAnswer;
import java.util.Set;

/**
 * What KataGo makes of a position of a fight, seen by the player.
 *
 * @param lead the player's lead in points
 * @param winrate the player's odds to win the game, from 0 to 1
 * @param life how sure the group of the fight is of its life when both sides go on playing, from 0
 *     to 1. NaN without a group
 */
public record Reading(double lead, double winrate, double life) {
  static Reading of(StudyAnswer answer, boolean playerToMove, double life) {
    double lead = answer.bestLead();
    double winrate = answer.bestWinrate();
    return playerToMove ? new Reading(lead, winrate, life) : new Reading(-lead, 1 - winrate, life);
  }

  /**
   * How sure the group of a fight is of its life; stones that were captured count as dead. A few
   * stones may go another way than the rest, but half a group that lives is neither saved nor
   * killed: the player has to get their way with three quarters of it.
   *
   * @param target the stones the group had at the start of the fight
   */
  static double life(Boss boss, StudyAnswer answer, boolean playerToMove, Set<Integer> target) {
    if (target.isEmpty() || answer.ownership().length == 0) return Double.NaN;
    boolean own = playerToMove == (boss == Boss.TIGER);
    double[] each =
        target.stream()
            .mapToDouble(stone -> own ? answer.ownership()[stone] : -answer.ownership()[stone])
            .sorted()
            .toArray();
    int quarter = (each.length - 1) / 4;
    double owned = each[boss == Boss.TIGER ? quarter : each.length - 1 - quarter];
    return Math.max(0, Math.min(1, (owned + 1) / 2));
  }
}
