package featurecat.lizzie.house;

import java.util.List;

/**
 * Where a player stands among the houses.
 *
 * @param reach how much further than usual at their level they go from the last stones, in the
 *     usual difference between two players
 * @param height how much higher than usual they build, likewise
 * @param doubt how far both can be off
 * @param games the games it was found out from
 * @param way where they stood with older games, oldest first; each with its epoch day
 * @param walk where the first of those games put them, and more and more of them; each with how
 *     many they were
 */
public record Sorting(
    double reach, double height, double doubt, int games, List<Stand> way, List<Stand> walk) {
  /** Where somebody stood once. */
  public record Stand(double reach, double height, long at) {
    public House house() {
      return House.at(reach, height);
    }
  }

  public Sorting {
    way = List.copyOf(way);
    walk = List.copyOf(walk);
  }

  public House house() {
    return House.at(reach, height);
  }

  /** The house next to theirs that is nearest. */
  public House neighbour() {
    double r = Math.abs(reach);
    double h = Math.abs(height);
    return r > h ? House.at(0, height) : House.at(reach, 0);
  }

  /** Whether more games would hardly change the house. */
  public boolean isSure() {
    return !fits(neighbour());
  }

  /** Whether they may well belong to {@code house}, as far as these games can tell. */
  public boolean fits(House house) {
    if (house == house()) return true;
    double along = house == House.WIND || house == House.FIRE ? reach : height;
    double across = house == House.WIND || house == House.FIRE ? height : reach;
    if (house == House.FIRE || house == House.MOUNTAIN) along = -along;
    // how far it is to the nearest place where that house would be theirs
    double away =
        along <= -Math.abs(across)
            ? Math.hypot(along, across)
            : (Math.abs(across) - along) / Math.sqrt(2);
    return away < doubt;
  }
}
