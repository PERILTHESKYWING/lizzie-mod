package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.study.AnswerLog.Answer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClimbTest {
  private final List<Answer> fights = new ArrayList<>();

  private void fought(Boss boss, int level, boolean won) {
    fights.add(
        new Answer(
            Instant.ofEpochSecond(fights.size()),
            Fight.KIND,
            "",
            boss.id(),
            "",
            won,
            level,
            0,
            "",
            0,
            boss.id() + ":g:1",
            0));
  }

  @Test
  void aNewPlayerStartsAtTheirOwnRankWithEverybodyButTheSummitOpen() {
    Climb climb = Climb.of(fights, 21);
    assertTrue(climb.isNew());
    assertEquals(21, climb.level());
    assertEquals(0, climb.climbed());
    for (Boss boss : Boss.PATH) assertTrue(climb.isOpen(boss));
    assertFalse(climb.isOpen(Boss.IMMORTAL));
    assertEquals(Set.of(), climb.beaten());
  }

  @Test
  void winsAndLossesAreCountedOnTheMountainOfNow() {
    fought(Boss.FOX, 21, false);
    fought(Boss.FOX, 21, true);
    fought(Boss.FOX, 21, false);
    fought(Boss.FOX, 21, false);
    fought(Boss.TIGER, 24, true);
    Climb climb = Climb.of(fights, 25);
    assertEquals(21, climb.level(), "the first fight says where the climb began");
    assertEquals(new Climb.Record(1, 2, 1), climb.record(Boss.FOX));
    assertTrue(climb.isBeaten(Boss.FOX));
    assertFalse(climb.isBeaten(Boss.TIGER));
    assertEquals(Set.of(Boss.FOX), climb.beaten());
  }

  @Test
  void theSummitOpensOnceEverybodyWasBeatenAndTheNextMountainAfterIt() {
    for (Boss boss : Boss.PATH) fought(boss, 21, true);
    assertTrue(Climb.of(fights, 21).isOpen(Boss.IMMORTAL));
    assertEquals(21, Climb.of(fights, 21).level());
    fought(Boss.IMMORTAL, 21, true);
    Climb next = Climb.of(fights, 21);
    assertEquals(22, next.level());
    assertEquals(1, next.climbed());
    assertEquals(Set.of(), next.beaten());
    assertFalse(next.isOpen(Boss.IMMORTAL));
    fought(Boss.FOX, 22, true);
    assertTrue(Climb.of(fights, 21).isBeaten(Boss.FOX));
  }

  @Test
  void nineDanIsTheLastMountain() {
    for (Boss boss : Boss.values()) fought(boss, 28, true);
    Climb climb = Climb.of(fights, 28);
    assertEquals(28, climb.level());
    assertEquals(8, climb.beaten().size());
  }

  @Test
  void aBossOfALaterVersionIsPassedOver() {
    fought(Boss.FOX, 21, true);
    Answer known = fights.get(0);
    fights.add(
        new Answer(
            known.at(), Fight.KIND, "", "phoenix", "", true, 21, 0, "", 0, "phoenix:g:1", 0));
    assertEquals(Set.of(Boss.FOX), Climb.of(fights, 21).beaten());
  }
}
