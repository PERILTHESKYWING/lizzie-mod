package featurecat.lizzie.boss;

import featurecat.lizzie.study.StudyAnswer;
import java.util.Set;

/**
 * What KataGo makes of a position of a fight, seen by the player.
 *
 * @param lead the player's lead in points
 * @param winrate the player's odds to win the game, from 0 to 1
 * @param life how sure the group of the fight is of its life, whoever's it is; NaN without one
 */
public record Reading(double lead, double winrate, double life) {
  static Reading of(StudyAnswer answer, boolean playerToMove, Set<Integer> target, boolean owner) {
    double lead = answer.bestLead();
    double winrate = answer.bestWinrate();
    double life = Double.NaN;
    if (!target.isEmpty() && answer.ownership().length > 0) {
      double owned = 0;
      for (int stone : target) owned += answer.ownership()[stone];
      owned /= target.size();
      // KataGo says it for the side to move, and the group is the player's or the boss's.
      if (playerToMove != owner) owned = -owned;
      life = Math.max(0, Math.min(1, (owned + 1) / 2));
    }
    return playerToMove ? new Reading(lead, winrate, life) : new Reading(-lead, 1 - winrate, life);
  }
}
