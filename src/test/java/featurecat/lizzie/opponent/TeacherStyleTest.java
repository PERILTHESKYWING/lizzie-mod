package featurecat.lizzie.opponent;

import static featurecat.lizzie.opponent.TurnFixture.board;
import static featurecat.lizzie.opponent.TurnFixture.option;
import static featurecat.lizzie.opponent.TurnFixture.problem;
import static featurecat.lizzie.opponent.TurnFixture.turn;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.training.Lesson;
import featurecat.lizzie.training.PositionReview;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TeacherStyleTest {
  private final TeacherStyle teacher = new TeacherStyle();

  @Test
  void prefersTheMoveThatLeavesASolvableProblem() {
    Map<String, PositionReview> after =
        Map.of(
            "Q10", problem(0.95, 8.0), // everybody finds the answer
            "R14", problem(0.40, 8.0), // some do, and it matters
            "K4", problem(0.40, 0.3)); // some do, but it hardly matters

    double[] appeal =
        teacher.appeal(
            turn(
                board(""),
                5.0,
                moves -> after,
                option("Q10", 0.4, 0.0),
                option("R14", 0.3, 0.5),
                option("K4", 0.3, 0.5)));

    assertEquals(1.0, appeal[0], 1e-12);
    assertTrue(appeal[1] > 5.0, "a problem worth setting: " + appeal[1]);
    assertTrue(appeal[2] < 2.0, "a trifle: " + appeal[2]);
  }

  @Test
  void looksOnlyAtGoodMovesTheRankPlays() {
    List<String> asked = new ArrayList<>();
    Turn turn =
        turn(
            board(""),
            5.0,
            moves -> {
              asked.addAll(moves);
              return Map.of();
            },
            option("Q10", 0.60, 0.0),
            option("R14", 0.20, 1.2),
            option("C3", 0.15, 4.0),
            option("A1", 0.01, 0.2),
            new MoveOption("K4", 0.10, 0, Double.NaN, Double.NaN, Double.NaN));

    double[] appeal = teacher.appeal(turn);

    assertEquals(List.of("Q10", "R14"), asked);
    assertArrayEquals(new double[] {1, 1, 1, 1, 1}, appeal, 1e-12);
  }

  @Test
  void givesMoreAwayWhenFarAheadToKeepTheGameAlive() {
    MoveOption best = option("Q10", 0.6, 0.0);
    MoveOption gift = option("R14", 0.4, 3.0);

    assertEquals(
        List.of(best), TeacherStyle.candidates(turn(board(""), 2.0, Lookahead.NONE, best, gift)));
    assertEquals(
        List.of(best, gift),
        TeacherStyle.candidates(turn(board(""), 25.0, Lookahead.NONE, best, gift)));

    Turn ahead =
        turn(
            board(""),
            25.0,
            moves -> Map.of("Q10", problem(0.95, 8.0), "R14", problem(0.4, 8.0)),
            best,
            gift);
    assertTrue(StyleWeights.apply(teacher, ahead, new double[] {0.6, 0.4})[1] > 0.7);
  }

  @Test
  void aSingleGoodMoveNeedsNoQuestions() {
    double[] appeal =
        teacher.appeal(
            turn(
                board(""),
                5.0,
                moves -> {
                  throw new AssertionError("asked about " + moves);
                },
                option("Q10", 0.9, 0.0),
                option("R14", 0.1, 5.0)));

    assertArrayEquals(new double[] {1.0, 1.0}, appeal, 1e-12);
  }

  @Test
  void aLessonIsWorthMostWhereSomeOfTheRankFindTheMove() {
    double worth = Lesson.of(problem(0.4, 8.0)).worth();

    assertTrue(worth > Lesson.of(problem(0.05, 8.0)).worth(), "nearly nobody finds it");
    assertTrue(worth > Lesson.of(problem(0.80, 8.0)).worth(), "nearly everybody finds it");
    assertTrue(worth > Lesson.of(problem(0.4, 2.0)).worth(), "less is at stake");
    assertEquals(0.0, Lesson.of(problem(0.95, 8.0)).worth(), 1e-12);
  }

  @Test
  void aProblemHasSomethingToFindAndSomethingToLose() {
    assertTrue(Lesson.of(problem(0.4, 5.0)).isHardSpot());
    assertFalse(Lesson.of(problem(0.8, 5.0)).isHardSpot());
    assertFalse(Lesson.of(problem(0.4, 1.5)).isHardSpot());
    assertNull(Lesson.of(null));
    assertNull(Lesson.of(new PositionReview(0.0, 1.0, List.of(), Map.of())));
  }

  @Test
  void aMoveNearTheBestOneCountsAsFoundAndAnUnsearchedOneAsMissed() {
    PositionReview review =
        new PositionReview(
            0.0,
            20.0,
            List.of(
                new PositionReview.Candidate("K10", 30, 4.0),
                new PositionReview.Candidate("C3", 20, 3.2)),
            Map.of("K10", 0.2, "C3", 0.3, "Q4", 0.4, "pass", 0.1));

    Lesson lesson = Lesson.of(review);

    assertEquals(0.5 / 0.9, lesson.found(), 1e-12);
    assertEquals(3.0, lesson.stake(), 1e-12);
  }
}
