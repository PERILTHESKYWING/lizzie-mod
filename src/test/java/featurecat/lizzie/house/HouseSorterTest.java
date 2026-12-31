package featurecat.lizzie.house;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class HouseSorterTest {
  private static final double DAN = 9.5;
  private static final long TODAY = LocalDate.of(2026, 12, 31).toEpochDay();

  private final Random chance = new Random(5);
  private final List<HouseSorter.Game> games = new ArrayList<>();

  /** A game's manner around what is usual, {@code reach} and {@code height} spreads off. */
  private Manner manner(double level, double reach, double height) {
    Usual usual = Usual.at(level);
    return new Manner(
        usual.reach() + reach * usual.reachSpread() + 0.18 * chance.nextGaussian(),
        usual.height() + height * usual.heightSpread() + 0.29 * chance.nextGaussian());
  }

  private void play(String who, int count, long until, double reach, double height) {
    for (int i = 0; i < count; i++) {
      Manner own = manner(DAN, reach, height);
      Manner other = manner(DAN, 0, 0);
      boolean black = i % 2 == 0;
      games.add(
          new HouseSorter.Game(
              games.size(),
              until - i,
              black ? side(who, own, DAN) : nobody(other),
              black ? nobody(other) : side(who, own, DAN)));
    }
  }

  private static HouseSorter.Side side(String who, Manner manner, double level) {
    return new HouseSorter.Side(who, manner, level, 0);
  }

  private static HouseSorter.Side nobody(Manner manner) {
    return side("", manner, Double.NaN);
  }

  /** The same games as if somebody had been of another level in them. */
  private Sorting asOf(double level, double unsure) {
    List<HouseSorter.Game> same =
        games.stream()
            .map(
                g ->
                    new HouseSorter.Game(
                        g.id(),
                        g.day(),
                        new HouseSorter.Side(g.black().id(), g.black().manner(), level, unsure),
                        g.white()))
            .toList();
    return HouseSorter.sort(same).get("kyu");
  }

  private Map<String, Sorting> sorted() {
    return HouseSorter.sort(games);
  }

  @Test
  void everybodyFindsTheHouseTheyPlayLike() {
    play("wind", 200, TODAY, 2, 0);
    play("fire", 200, TODAY, -2, 0);
    play("forest", 200, TODAY, 0, 2);
    play("mountain", 200, TODAY, 0, -2);
    Map<String, Sorting> all = sorted();
    assertEquals(House.WIND, all.get("wind").house());
    assertEquals(House.FIRE, all.get("fire").house());
    assertEquals(House.FOREST, all.get("forest").house());
    assertEquals(House.MOUNTAIN, all.get("mountain").house());
    assertTrue(all.values().stream().allMatch(Sorting::isSure));
  }

  @Test
  void aRankIsNoStyle() {
    for (int i = 0; i < 200; i++) {
      games.add(
          new HouseSorter.Game(
              games.size(),
              TODAY,
              side("kyu", manner(-8.5, 0, 2), -8.5),
              nobody(manner(-8.5, 0, 0))));
    }
    assertEquals(House.FOREST, asOf(-8.5, 0).house());
    // the same games by a professional would be those of somebody who never leaves a fight
    assertEquals(House.FIRE, asOf(Usual.PROFESSIONAL, 0).house());
  }

  @Test
  void whoeverGotStrongerWasNoOtherPlayerBefore() {
    for (int i = 0; i < 400; i++) {
      double then = i < 200 ? 9.5 : -8.5;
      games.add(
          new HouseSorter.Game(
              games.size(),
              TODAY - 2 * i,
              side("who", manner(then, 0, 2), then),
              nobody(manner(then, 0, 0))));
    }
    Sorting s = sorted().get("who");
    assertEquals(House.FOREST, s.house());
    assertEquals(2, s.way().size());
    for (Sorting.Stand before : s.way()) assertEquals(House.FOREST, before.house());
  }

  @Test
  void aDoubtfulLevelMakesADoubtfulHouse() {
    for (int i = 0; i < 200; i++) {
      games.add(
          new HouseSorter.Game(
              games.size(), TODAY, side("kyu", manner(10, 1, 0), 10), nobody(manner(10, 0, 0))));
    }
    assertTrue(asOf(10, 0.5).doubt() > asOf(10, 0).doubt() + 0.3);
    assertEquals(asOf(10, 0).reach(), asOf(10, 0.5).reach(), 1e-9);
  }

  @Test
  void aProfessionalIsMeasuredAgainstProfessionals() {
    assertEquals(-0.445, Usual.at(Usual.PROFESSIONAL).reach(), 1e-9);
    assertEquals(Usual.at(Usual.PROFESSIONAL), Usual.at(12));
  }

  @Test
  void fewGamesPullNobodyFarFromTheMiddle() {
    play("few", HouseSorter.FEWEST, TODAY, 2, 0);
    play("many", 200, TODAY, 2, 0);
    play("fewer", HouseSorter.FEWEST - 1, TODAY, 2, 0);
    Map<String, Sorting> all = sorted();
    assertNull(all.get("fewer"));
    assertTrue(all.get("few").doubt() > all.get("many").doubt());
    assertEquals(HouseSorter.FEWEST, all.get("few").games());
    assertFalse(all.containsKey(""));
  }

  @Test
  void nobodyIsSortedWithoutALevel() {
    for (int i = 0; i < 100; i++) {
      games.add(
          new HouseSorter.Game(
              i, TODAY, side("who", manner(DAN, 2, 0), Double.NaN), nobody(manner(DAN, 0, 0))));
    }
    assertTrue(sorted().isEmpty());
  }

  @Test
  void theNewestGamesDecideAndTheOldOnesAreTheWay() {
    play("late", 200, TODAY, 0, 2);
    play("late", 200, TODAY - 1500, -2, 0);
    Sorting s = sorted().get("late");
    assertEquals(House.FOREST, s.house());
    assertEquals(200, s.games());
    assertEquals(2, s.way().size());
    assertEquals(House.FIRE, s.way().get(0).house());
    assertEquals(House.FIRE, s.way().get(1).house());
    assertTrue(s.way().get(0).at() < s.way().get(1).at());
  }

  @Test
  void theWalkEndsWhereTheyStand() {
    play("who", 150, TODAY, 1, 0);
    Sorting s = sorted().get("who");
    assertEquals(1, s.walk().get(0).at());
    Sorting.Stand last = s.walk().get(s.walk().size() - 1);
    assertEquals(150, last.at());
    assertEquals(s.reach(), last.reach(), 1e-9);
    assertEquals(s.height(), last.height(), 1e-9);
    assertTrue(s.walk().size() < 20, "a short film");
  }

  @Test
  void whatEverybodyDoesInThoseYearsIsNoStyle() {
    long then = LocalDate.of(1965, 6, 1).toEpochDay();
    for (int i = 0; i < 30; i++) play("other" + i, 100, then, 0, -2);
    play("low", 200, then, -1.2, -2);
    assertEquals(House.FIRE, sorted().get("low").house());
    games.clear();
    play("low", 200, then, -1.2, -2);
    assertEquals(House.MOUNTAIN, sorted().get("low").house(), "nobody to compare with");
  }

  @Test
  void theNearestOtherHouseIsNextDoor() {
    Sorting s = new Sorting(1.5, -1.2, 0.4, 100, List.of(), List.of());
    assertEquals(House.WIND, s.house());
    assertEquals(House.MOUNTAIN, s.neighbour());
    assertFalse(s.isSure());
    Sorting t = new Sorting(0.2, 1.4, 0.4, 100, List.of(), List.of());
    assertEquals(House.FOREST, t.house());
    assertEquals(House.WIND, t.neighbour());
    assertTrue(t.isSure());
  }
}
