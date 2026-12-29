package featurecat.lizzie.boss;

/**
 * How a fight on the board is measured and when it is over, always seen by the player: the lead in
 * points, or how sure the life or death they fight for is, from 0 (the boss gets its way) to 1.
 *
 * @param life whether it is about one group
 * @param won the measure that wins, with the boss to move
 * @param lost the measure that loses
 * @param hold how many of the player's moves in a row it has to stay there: a group that lives has
 *     to live through a few attacks
 * @param moves the player's moves after which the measure decides
 */
record Terms(boolean life, double won, double lost, int hold, int moves) {
  /** The measure at which neither side has the better of it. */
  double even() {
    return life ? 0.5 : 0;
  }

  /** What the boss has to give away for the player to notice. */
  double slip() {
    return life ? 0.15 : 2.5;
  }
}
