package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.rules.HandicapPoints;
import featurecat.lizzie.study.StudyRank;
import java.util.List;
import java.util.Set;

/**
 * The start of the fight with the Immortal: a whole game against KataGo with the stones a player of
 * the mountain's rank needs, one fewer on every mountain. Two are left for the best players there
 * are. Where the board has no more star points, the stones of old handicap charts follow: the wind
 * bells below the corner stars (13), then the four in the middle (17). What is still missing the
 * Immortal gives in points.
 */
public final class Summit {
  /** The stones a 9 dan gets. */
  private static final int FEWEST = 2;

  private static final int STARS = 9;
  private static final int[][] BELLS = {{2, 2}, {16, 2}, {2, 16}, {16, 16}};
  private static final int[][] MIDDLE = {{6, 6}, {12, 6}, {6, 12}, {12, 12}};

  /** What a stone is worth in the opening. */
  private static final int POINTS = 12;

  private static final int SIZE = 19;

  private Summit() {}

  /** The stones a player of the rank needs against KataGo. */
  static int needed(int level) {
    return FEWEST + StudyRank.dan(9).index() - new StudyRank(level).index();
  }

  /** The stones on the board; the rest is given as komi. */
  static int stones(int level) {
    int needed = needed(level);
    if (needed <= STARS) return needed;
    return needed < STARS + 4 ? STARS : needed < STARS + 8 ? STARS + 4 : STARS + 8;
  }

  public static Challenge start(int level) {
    GoPosition start = new GoPosition(SIZE, SIZE);
    int stones = stones(level);
    for (int[] point : HandicapPoints.of(SIZE, SIZE, Math.min(STARS, stones))) put(start, point);
    if (stones > STARS) for (int[] point : BELLS) put(start, point);
    if (stones > STARS + 4) for (int[] point : MIDDLE) put(start, point);
    start.setBlackToMove(false);
    double komi = 0.5 - POINTS * (needed(level) - stones);
    GameMetadata info =
        new GameMetadata(
            "", "", "", "", "", "", "", "", "", SIZE, SIZE, "Chinese", komi, stones, "");
    PlayedGame game =
        new PlayedGame("stones-" + needed(level), info, start, new int[0], new boolean[0]);
    return new Challenge(
        Boss.IMMORTAL, game, true, false, Set.of(), komi, false, level, 0, false);
  }

  private static void put(GoPosition position, int[] point) {
    position.setStone(point[1] * SIZE + point[0], GoPosition.BLACK);
  }
}
