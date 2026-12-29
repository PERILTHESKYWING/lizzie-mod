package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.rules.HandicapPoints;
import featurecat.lizzie.study.StudyRank;
import java.util.Set;

/**
 * The stones the Immortal gives, by Go's own ladder: one rank is one stone. The best players of the
 * world hold their own against a program with two, so 9 dan gets three, and every rank below one
 * more, up to nine at 3 dan. Whoever needs more than that meets an Immortal that is nine ranks
 * above them instead of KataGo at its best, which again is worth nine stones.
 */
public final class ImmortalStones {
  private static final int MOST = 9;

  /** 9 dan and the stones it gets. */
  private static final int STRONGEST = StudyRank.dan(9).index();

  private static final int FEWEST = 3;

  /** From this rank on KataGo plays as well as it can. */
  private static final int FULL_STRENGTH = STRONGEST - (MOST - FEWEST);

  private static final double KOMI = 0.5;

  private ImmortalStones() {}

  /**
   * How many stones a player gets.
   *
   * @param level the rank of the mountain
   * @param size the lines of the board: 19, 13 or 9; on a smaller board a stone is worth more ranks
   * @return 0 when Black plays first and that is all
   */
  public static int stones(int level, int size) {
    int ranks = Math.min(MOST, FEWEST + STRONGEST - Math.min(STRONGEST, level));
    int stones = size >= 19 ? ranks : (int) Math.ceil(ranks / (size >= 13 ? 2.5 : 4));
    return stones < 2 ? 0 : stones;
  }

  /** Whether the Immortal on this mountain is KataGo itself. */
  public static boolean isKataGo(int level) {
    return level >= FULL_STRENGTH;
  }

  /** The rank the Immortal plays at while it is not KataGo itself. */
  static StudyRank strength(int level) {
    return new StudyRank(level + MOST);
  }

  /** The start of a game on the summit: the player has Black, and the Immortal moves first. */
  public static Challenge challenge(int level, int size) {
    int stones = stones(level, size);
    GoPosition start = new GoPosition(size, size);
    for (int[] point : HandicapPoints.of(size, size, stones)) {
      start.setStone(point[1] * size + point[0], GoPosition.BLACK);
    }
    start.setBlackToMove(stones == 0);
    GameMetadata info =
        new GameMetadata(
            "", "", "", "", "", "", "", "", "", size, size, "Chinese", KOMI, stones, "");
    PlayedGame game =
        new PlayedGame("immortal-" + stones + "-" + size, info, start, new int[0], new boolean[0]);
    return new Challenge(
        Boss.IMMORTAL, game, true, stones == 0, Set.of(), KOMI, false, level, 0, false);
  }
}
