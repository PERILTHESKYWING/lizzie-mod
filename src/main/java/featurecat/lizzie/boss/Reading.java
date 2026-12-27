package featurecat.lizzie.boss;

import featurecat.lizzie.study.StudyAnswer;
import java.util.Set;

/**
 * What KataGo makes of a position of a fight, seen by the player.
 *
 * @param lead the player's lead in points
 * @param winrate the player's odds to win the game, from 0 to 1
 * @param life how sure the group of the fight is of its life if the player looks away for a move,
 *     from 0 to 1: alive is what lives even then, dead what dies even then. NaN without a group
 */
public record Reading(double lead, double winrate, double life) {
  static Reading of(StudyAnswer answer, boolean playerToMove, double life) {
    double lead = answer.bestLead();
    double winrate = answer.bestWinrate();
    return playerToMove ? new Reading(lead, winrate, life) : new Reading(-lead, 1 - winrate, life);
  }

  /**
   * How sure a group is of its life; stones that were captured count as dead.
   *
   * @param target the stones the group had at the start of the fight
   * @param own whether they belong to the side to move
   */
  static double life(StudyAnswer answer, Set<Integer> target, boolean own) {
    if (target.isEmpty() || answer.ownership().length == 0) return Double.NaN;
    double owned = 0;
    for (int stone : target) owned += answer.ownership()[stone];
    owned /= target.size();
    return Math.max(0, Math.min(1, ((own ? owned : -owned) + 1) / 2));
  }
}
