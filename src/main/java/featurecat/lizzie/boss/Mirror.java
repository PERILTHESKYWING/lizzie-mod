package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.study.AnswerLog;
import java.util.List;
import java.util.Set;

/**
 * The player's own reflection: it knows their openings, their corners and their shapes, and it is
 * as strong as the mountain. Every fight begins on the empty board, with colours taking turns.
 */
public final class Mirror implements Manner {
  private static final double KOMI = 7.5;

  private final Ghost ghost;

  /**
   * @param ghost the player's own
   */
  public Mirror(Ghost ghost) {
    this.ghost = ghost;
  }

  @Override
  public double[] odds(GoPosition position, double[] human) {
    int size = position.width() * position.height();
    int count = 0;
    for (int p = 0; p < size; p++) if (human[p] > 0) count++;
    int[] points = new int[count];
    double[] usual = new double[count];
    int next = 0;
    for (int p = 0; p < size; p++) {
      if (human[p] <= 0) continue;
      points[next] = p;
      usual[next++] = human[p];
    }
    double[] own = ghost.habits().odds(position, position.isBlackToMove(), points, usual);
    double[] odds = human.clone();
    for (int i = 0; i < count; i++) odds[points[i]] = own[i];
    return odds;
  }

  /**
   * The start of the next fight on the mountain of rank {@code level}.
   *
   * @param answers all of the player's answers: they had Black last time, or White
   */
  public static Challenge challenge(int level, List<AnswerLog.Answer> answers) {
    long before =
        answers.stream()
            .filter(a -> a.kind().equals(Fight.KIND) && a.answer().equals(Boss.MIRROR.id()))
            .count();
    GameMetadata info =
        new GameMetadata("", "", "", "", "", "", "", "", "", 19, 19, "Chinese", KOMI, 0, "");
    PlayedGame game =
        new PlayedGame(
            "mirror-" + (before + 1), info, new GoPosition(19, 19), new int[0], new boolean[0]);
    return new Challenge(
        Boss.MIRROR, game, before % 2 == 0, true, Set.of(), KOMI, false, level, 50, true);
  }
}
