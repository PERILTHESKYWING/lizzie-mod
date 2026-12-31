package featurecat.lizzie.gui;

import featurecat.lizzie.house.Houses;
import featurecat.lizzie.house.Sorting;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A library of players in houses, for pictures and tests of the pages that show them. */
final class SampleHouses {
  private SampleHouses() {}

  /**
   * @param id the player's
   * @param reach where they stand
   * @param doubt with a large one they may choose a house
   * @param known others who must be there, too
   */
  static Houses of(String id, double reach, double height, double doubt, List<String> known) {
    List<Sorting.Stand> way =
        List.of(new Sorting.Stand(1.2, 0.8, 20100), new Sorting.Stand(-0.4, 1.4, 20190));
    List<Sorting.Stand> walk = new ArrayList<>();
    for (int i = 1; i <= 20; i++) {
      walk.add(new Sorting.Stand(reach * i / 20 + 0.5 / i, height * i / 20 - 0.5 / i, 10 * i));
    }
    List<Houses.Member> all = new ArrayList<>();
    all.add(new Houses.Member(id, id, new Sorting(reach, height, doubt, 200, way, walk)));
    Random random = new Random(7);
    for (int i = 0; i < 60; i++) {
      String name = i < known.size() ? known.get(i) : "Player " + i;
      all.add(
          new Houses.Member(
              name,
              name,
              new Sorting(
                  1.5 * random.nextGaussian(),
                  1.5 * random.nextGaussian(),
                  0.3,
                  200 - 3 * i,
                  List.of(),
                  List.of())));
    }
    return new Houses(id, 200, all);
  }
}
