package featurecat.lizzie.house;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HouseRegisterTest {
  @TempDir Path folder;

  private static Sorting at(double reach, double height) {
    return new Sorting(reach, height, 0.25, 200, List.of(), List.of());
  }

  private static Houses found(double reach, double height) {
    return new Houses(
        "me me",
        200,
        List.of(
            new Houses.Member("ann", "Ann", at(2, 0)),
            new Houses.Member("me me", "Me", at(reach, height))));
  }

  private Houses.Member settled(double reach, double height) {
    Houses all = HouseRegister.open(folder).settle(found(reach, height), List.of());
    assertEquals(House.WIND, all.member("ann").house());
    return all.member("me me");
  }

  @Test
  void aPlayerBetweenTwoHousesStaysInTheFirstOne() {
    assertEquals(House.FIRE, settled(-0.5, 0.4).house());
    Houses.Member me = settled(-0.4, 0.5);
    assertEquals(House.FIRE, me.house());
    assertEquals(House.FOREST, me.other(), "and may go to the one that fits as well");
    assertEquals(House.FOREST, settled(0, 1.5).house(), "until the games speak against it");
    assertEquals(House.FOREST, settled(-0.5, 0.4).house());
  }

  @Test
  void aPlayerBetweenTwoHousesMayChoose() {
    assertEquals(House.FIRE, settled(-0.5, 0.4).house());
    HouseRegister.open(folder).join("me me", House.FOREST);
    Houses.Member me = settled(-0.5, 0.4);
    assertEquals(House.FOREST, me.house());
    assertEquals(House.FIRE, me.other());
  }

  @Test
  void aChoiceTheGamesSpeakAgainstDoesNotLast() {
    HouseRegister.open(folder).join("me me", House.WIND);
    Houses.Member me = settled(-2, 0);
    assertEquals(House.FIRE, me.house());
    assertNull(me.other());
  }

  @Test
  void aNameJoinedToAnotherOneBringsTheHouseAlong() {
    HouseRegister.open(folder).join("old name", House.FOREST);
    Houses found = found(-0.5, 0.4);
    Houses all = HouseRegister.open(folder).settle(found, List.of("nobody", "old name"));
    assertEquals(House.FOREST, all.member("me me").house());
    assertEquals(House.FOREST, settled(-0.5, 0.4).house(), "and it is kept under the new one");
  }

  @Test
  void nobodyIsPutAnywhereWithoutGames() {
    Houses nobody = new Houses("", 0, List.of());
    assertSame(nobody, HouseRegister.open(folder).settle(nobody, List.of()));
    assertFalse(folder.resolve(HouseRegister.FILE).toFile().exists());
  }

  @Test
  void whatFitsIsMeasuredToTheNearestPlaceOfThatHouse() {
    assertTrue(at(0.1, 0.1).fits(House.MOUNTAIN), "in the middle all four fit");
    assertTrue(at(1, 0.8).fits(House.FOREST));
    assertFalse(at(1, 0.8).fits(House.MOUNTAIN));
    assertFalse(at(1, 0.6).fits(House.FOREST));
    assertFalse(at(-1, 0).fits(House.WIND));
    assertTrue(at(-1, 0).fits(House.FIRE));
  }
}
