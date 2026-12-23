package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LessonTest {
  /** Q16 is best, R16 as good; K10 and what the search did not see cost points. */
  private static PositionReview position(double q16, double r16, double k10, double unseen) {
    return new PositionReview(
        4.0,
        12.0,
        List.of(
            new PositionReview.Candidate("Q16", 300, 5.0),
            new PositionReview.Candidate("R16", 60, 4.5),
            new PositionReview.Candidate("K10", 40, -3.0)),
        Map.of("Q16", q16, "R16", r16, "K10", k10, "A1", unseen));
  }

  @Test
  void anyMoveWithinAPointCountsAsFound() {
    Lesson lesson = Lesson.of(position(0.2, 0.1, 0.5, 0.0));

    assertEquals(0.3 / 0.8, lesson.found(), 1e-9, "the rank's odds add up to 80% here");
    assertEquals(8.0, lesson.stake(), 1e-9);
    assertTrue(lesson.isHardSpot());
  }

  @Test
  void whatTheSearchDidNotSeeIsAModestLoss() {
    Lesson lesson = Lesson.of(position(0.3, 0.0, 0.0, 0.7));

    assertEquals(3.0, lesson.stake(), 1e-9);
    assertFalse(lesson.isHardSpot(), "nothing the search saw says it was costly");
  }

  @Test
  void aMoveMostPlayersFindIsNoHardSpot() {
    assertFalse(Lesson.of(position(0.6, 0.0, 0.4, 0.0)).isHardSpot());
  }

  @Test
  void theBestLessonIsNeitherObviousNorHopeless() {
    double third = Lesson.of(position(0.35, 0.0, 0.65, 0.0)).worth();

    assertTrue(third > Lesson.of(position(0.8, 0.0, 0.2, 0.0)).worth());
    assertTrue(third > Lesson.of(position(0.02, 0.0, 0.98, 0.0)).worth());
    assertEquals(0.0, Lesson.of(position(0.95, 0.0, 0.05, 0.0)).worth(), 1e-9);
  }

  @Test
  void aPositionWithoutASearchOrARankHasNoLesson() {
    assertNull(Lesson.of(null));
    assertNull(Lesson.of(new PositionReview(0.0, 12.0, List.of(), Map.of("Q16", 1.0))));
    assertNull(
        Lesson.of(
            new PositionReview(
                0.0, 12.0, List.of(new PositionReview.Candidate("Q16", 10, 0.0)), Map.of())));
  }
}
