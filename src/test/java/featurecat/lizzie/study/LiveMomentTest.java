package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LiveMomentTest {
  private static StudyAnswer.Move move(String name, int visits, double winrate, double lead) {
    return new StudyAnswer.Move(name, visits, winrate, lead, 0.2, List.of(name));
  }

  private static StudyAnswer answer(StudyAnswer.Move... moves) {
    return new StudyAnswer(
        200,
        moves[0].winrate(),
        moves[0].lead(),
        List.of(moves),
        new double[0],
        new double[0],
        new double[0]);
  }

  private static final StudyAnswer EVEN =
      answer(move("Q4", 120, 0.5, 0), move("D4", 60, 0.49, -0.2));

  @Test
  void aPositionWithOneGoodMoveIsOne() {
    StudyAnswer now = answer(move("Q4", 150, 0.6, 2), move("D4", 30, 0.4, -3));
    LiveMoment moment = LiveMoment.of(90, EVEN, now).orElseThrow();
    assertFalse(moment.turned());
    assertEquals(5, moment.points(), 1e-9);
    assertTrue(LiveMoment.of(10, EVEN, now).isEmpty(), "but not in the opening");
  }

  @Test
  void aSecondMoveNobodyLookedAtSaysNothing() {
    StudyAnswer now = answer(move("Q4", 190, 0.6, 2), move("D4", 2, 0.1, -20));
    assertTrue(LiveMoment.of(90, EVEN, now).isEmpty());
  }

  @Test
  void aMoveEverybodyPlaysIsNoMoment() {
    StudyAnswer now =
        answer(
            new StudyAnswer.Move("Q4", 150, 0.6, 2, 0.9, List.of("Q4")), move("D4", 30, 0.4, -3));
    assertTrue(LiveMoment.of(90, EVEN, now).isEmpty());
  }

  @Test
  void aBigMistakeTurnsTheGame() {
    StudyAnswer now = answer(move("Q4", 120, 0.8, 6), move("D4", 60, 0.79, 5.8));
    LiveMoment moment = LiveMoment.of(90, EVEN, now).orElseThrow();
    assertTrue(moment.turned());
    assertEquals(6, moment.points(), 1e-9);
    assertTrue(LiveMoment.of(90, null, now).isEmpty(), "unknown without the position before");
    StudyAnswer decided = answer(move("Q4", 120, 0.99, 30), move("D4", 60, 0.99, 29));
    StudyAnswer lost = answer(move("Q4", 120, 0.02, -20), move("D4", 60, 0.02, -21));
    assertTrue(LiveMoment.of(200, lost, decided).isEmpty(), "ten points in a lost game are not");
  }
}
