package featurecat.lizzie.rating;

/**
 * What a single game says of a player: the level of the players who get such a grade on average,
 * and how far that can be off. Neither the ranks in the record nor the result count here.
 */
public record OneGame(double level, double off) {
  /** Null when too few moves could be judged. */
  public static OneGame of(GameRating.Side side) {
    if (!side.counts()) return null;
    double level = SkillModel.levelOf(side.rank());
    double slope = SkillModel.reading(level + 0.5) - SkillModel.reading(level - 0.5);
    return new OneGame(level, SkillModel.spread(level) / Math.max(0.2, slope));
  }
}
