package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class GrillFightTest {
  private static GrillFight.Position searched(int visits, GrillFight.Candidate... candidates) {
    return new GrillFight.Position(visits, 50, 0, true, List.of(candidates));
  }

  private static GrillFight.Candidate move(String name, double winrate, double lead) {
    return new GrillFight.Candidate(name, 300, winrate, lead);
  }

  private static int[] p(int x, int y) {
    return new int[] {x, y};
  }

  /** A fight in the lower right: the blunder at Q4 and the engine's move at R3. */
  private static GrillFight.Area lowerRight() {
    GrillFight.Stones none = GrillFight.Stones.empty(19, 19);
    return GrillFight.Area.empty(19, 19).with(p(15, 15), none).with(p(16, 16), none);
  }

  @Test
  void movesOnOrNearTheFightsGroundBelongToIt() {
    GrillFight.Area area = lowerRight();
    assertTrue(GrillFight.belongs(area, List.of(p(17, 17))), "next to it");
    assertTrue(GrillFight.belongs(area, List.of(p(13, 17))), "two lines away");
    assertFalse(GrillFight.belongs(area, List.of(p(12, 15))), "three lines away");
    assertFalse(GrillFight.belongs(area, List.of()));
    assertFalse(GrillFight.belongs(null, List.of(p(15, 15))));
  }

  @Test
  void theGroundTakesInEveryStoneOfTheGroupsAMoveTouches() {
    GrillFight.Stones stones = GrillFight.Stones.empty(19, 19);
    for (int x = 4; x <= 14; x++) {
      stones = stones.with(x, 12, false); // a long white wall along the bottom
    }
    stones = stones.with(3, 3, true);
    GrillFight.Area area = GrillFight.Area.empty(19, 19).with(p(15, 12), stones);

    assertTrue(area.contains(4, 12), "the far end of the wall the move touches");
    assertTrue(GrillFight.belongs(area, List.of(p(4, 14))), "a move against that end of the wall");
    assertFalse(area.contains(3, 3), "a stone that is not touched");
    assertFalse(GrillFight.belongs(area, List.of(p(3, 5))));
    assertEquals(12, area.size(), "the move and the eleven stones of the wall");
  }

  @Test
  void aKoThreatFarAwayBelongsWhenTheLineComesStraightBack() {
    GrillFight.Area area = lowerRight();
    // Threat at D16, answered at D15, then the ko in the corner again.
    List<int[]> koThreat = List.of(p(3, 3), p(3, 4), p(16, 15));
    assertTrue(GrillFight.belongs(area, koThreat));
    // A big move elsewhere: the line stays elsewhere.
    List<int[]> bigMove = List.of(p(3, 3), p(15, 3), p(9, 3));
    assertFalse(GrillFight.belongs(area, bigMove));
    assertFalse(
        GrillFight.belongs(area, List.of(p(3, 3), p(16, 15))), "no answer on the spot: no trip");
    assertFalse(GrillFight.belongs(area, List.of(p(3, 3))), "too short a line to tell");

    // Once the threat is played it is part of the fight, so the answer to it is too.
    GrillFight.Area withThreat = area.with(p(3, 3), GrillFight.Stones.empty(19, 19));
    assertTrue(GrillFight.belongs(withThreat, List.of(p(3, 4), p(16, 15))));
  }

  @Test
  void theFightIsOverWhenTurningAwayIsAboutAsGood() {
    GrillFight.Candidate local = move("Q3", 52, 1);
    assertTrue(
        GrillFight.urgent(List.of(local, move("K10", 41, -2)), List.of(true, false), true),
        "everything elsewhere loses 11%");
    assertFalse(
        GrillFight.urgent(List.of(local, move("K10", 50, 0)), List.of(true, false), true),
        "a big move elsewhere is about as good");
    assertTrue(
        GrillFight.urgent(List.of(local, move("R2", 51.5, 1)), List.of(true, true), true),
        "a second way to go on is still the fight");
    GrillFight.Candidate barelyLooked = new GrillFight.Candidate("K10", 10, 51, 0);
    assertTrue(
        GrillFight.urgent(List.of(local, barelyLooked), List.of(true, false), true),
        "a move the engine hardly looked at says nothing");
    assertTrue(GrillFight.urgent(List.of(local), List.of(true), true), "nothing else searched");
    assertFalse(GrillFight.urgent(List.of(), List.of(), true));
  }

  @Test
  void whereTheGameIsDecidedPointsSayWhetherTheFightStillMatters() {
    GrillFight.Candidate local = move("Q3", 95, 12);
    assertTrue(
        GrillFight.urgent(List.of(local, move("K10", 94.5, 9)), List.of(true, false), true),
        "half a percent, but three points");
    assertFalse(
        GrillFight.urgent(List.of(local, move("K10", 94.5, 11)), List.of(true, false), true));
  }

  @Test
  void theReplyComesFromTheSearchAfterTheAnswerOrElseFromTheLine() {
    GrillFight.Position after = searched(400, move("R3", 60, 2), move("K10", 55, 1));
    assertEquals(Optional.of("R3"), GrillFight.reply(after, List.of("Q4", "S5")));
    GrillFight.Position barely = searched(10, move("K10", 60, 2));
    assertEquals(Optional.of("S5"), GrillFight.reply(barely, List.of("Q4", "s5")));
    assertEquals(Optional.empty(), GrillFight.reply(null, List.of("Q4")));
    assertEquals(Optional.empty(), GrillFight.reply(null, List.of("Q4", "pass")));
  }

  @Test
  void aFightsNextMoveCountsAnyGoodMoveAsFound() {
    GrillFight.Position forcing = searched(800, move("Q3", 52, 1), move("K10", 41, -2));
    Optional<GrillPuzzle> next = GrillFight.nextMove(forcing, 25, false);
    assertTrue(next.isPresent());
    assertEquals("", next.get().gameMove(), "no game move in a fight's later moves");
    assertEquals(11, next.get().gameWinrateLoss(), 1e-9, "the runner-up's loss");
    assertEquals(25, next.get().moveNumber());

    GrillFight.Position open = searched(800, move("Q3", 52, 1), move("R2", 51, 0.5));
    GrillPuzzle loose = GrillFight.nextMove(open, 25, false).get();
    assertEquals(
        GrillVerdict.GOOD_LOSS + GrillVerdict.MIN_IMPROVEMENT,
        loose.gameWinrateLoss(),
        1e-9,
        "never so close that a good move would not count");
    GrillJudge.Position before =
        new GrillJudge.Position(
            800,
            52,
            1,
            false,
            List.of(
                new GrillJudge.Candidate("Q3", 500, 52, 1),
                new GrillJudge.Candidate("R2", 200, 47, 0),
                new GrillJudge.Candidate("K10", 100, 41, 0)));
    assertEquals(
        GrillVerdict.GOOD, GrillJudge.fromSearchBefore(before, loose, "R2").get().verdict());
    assertEquals(
        GrillVerdict.MISS, GrillJudge.fromSearchBefore(before, loose, "K10").get().verdict());
    assertTrue(GrillFight.nextMove(searched(0), 25, false).isEmpty());
  }

  @Test
  void aFightsVerdictIsItsWorstMove() {
    assertEquals(GrillVerdict.MISS, GrillFight.worst(GrillVerdict.GOOD, GrillVerdict.MISS));
    assertEquals(GrillVerdict.GOOD, GrillFight.worst(null, GrillVerdict.GOOD));
    assertTrue(GrillFight.MAX_MOVES >= 10, "long enough to play a whole fight out");
  }
}
