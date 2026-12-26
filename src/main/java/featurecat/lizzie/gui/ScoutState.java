package featurecat.lizzie.gui;

/**
 * How far the search in the opponents' games is, see {@link OpponentScout}.
 *
 * @param depth the place of the search depth in {@link PlayerStrengthChoices#DEPTHS}
 * @param known opponents who are done, of {@code all}
 * @param detail the player it is at, or what went wrong
 */
record ScoutState(boolean on, int depth, int known, int all, Doing doing, String detail) {
  enum Doing {
    OFF,
    /** There is no Fox game of the player to find opponents in. */
    NO_GAMES,
    /** Something else needs the engine. */
    WAITING,
    FETCHING,
    GRADING,
    DONE,
    NO_FOX,
    FAILED
  }
}
