package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GoPosition;

/** How one player's moves differ from those of everybody else of the rank. */
@FunctionalInterface
public interface Manner {
  /** Plays like anybody of the rank. */
  Manner USUAL = (position, human) -> human;

  /**
   * @param position the board with the player to move
   * @param human how often players of the rank play each point, row by row, with pass last and -1
   *     where nobody may play
   * @return the same for this one; {@code human} stays as it is
   */
  double[] odds(GoPosition position, double[] human);
}
