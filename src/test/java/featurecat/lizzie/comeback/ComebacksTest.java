package featurecat.lizzie.comeback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.BoardSymmetry;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyQuery;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

public class ComebacksTest {
  private static final LocalDate DAY = LocalDate.of(2026, 3, 1);

  /** A game with mistakes that lost these points, at moves 20, 30, 40... */
  public static MyGame game(String id, LocalDate day, double... lost) {
    List<MyGame.Mistake> mistakes = new ArrayList<>();
    for (int i = 0; i < lost.length; i++) {
      mistakes.add(new MyGame.Mistake(20 + 10 * i, "Q4", lost[i]));
    }
    return new MyGame(
        "me",
        id,
        day,
        true,
        "Snowpine",
        "3d",
        MyGame.Result.LOST,
        200,
        MyGame.State.READY,
        mistakes,
        false);
  }

  private static AnswerLog.Answer answer(String id, LocalDate day, boolean ok) {
    return new AnswerLog.Answer(
        day.atTime(12, 0).toInstant(ZoneOffset.UTC),
        Comebacks.KIND,
        "",
        "",
        "",
        ok,
        0,
        0,
        "",
        0,
        id,
        0);
  }

  private static Comebacks.Standing standing(AnswerLog.Answer... answers) {
    return Comebacks.standing(DAY, List.of(answers), ZoneOffset.UTC);
  }

  @Test
  void aMistakeComesBackAfterSevenThirtyAndNinetyDays() {
    assertEquals(DAY.plusDays(7), standing().due());
    LocalDate week = DAY.plusDays(7);
    assertEquals(week.plusDays(30), standing(answer("a", week, true)).due());
    LocalDate month = week.plusDays(30);
    assertEquals(
        month.plusDays(90), standing(answer("a", week, true), answer("a", month, true)).due());
    Comebacks.Standing over =
        standing(
            answer("a", week, true),
            answer("a", month, true),
            answer("a", month.plusDays(90), true));
    assertTrue(over.isGone());
    assertNull(over.due());
  }

  @Test
  void aMissStartsOver() {
    LocalDate week = DAY.plusDays(7);
    LocalDate month = week.plusDays(30);
    Comebacks.Standing standing = standing(answer("a", week, true), answer("a", month, false));
    assertEquals(0, standing.passed());
    assertEquals(month.plusDays(7), standing.due());
  }

  @Test
  void solvedOnTwoDevicesTheSameDayIsOneTime() {
    LocalDate week = DAY.plusDays(7);
    Comebacks.Standing twice = standing(answer("a", week, true), answer("a", week, true));
    assertEquals(1, twice.passed());
    assertEquals(week.plusDays(30), twice.due());
    Comebacks.Standing missed = standing(answer("a", week, false), answer("a", week, true));
    assertEquals(week.plusDays(7), missed.due(), "the miss counts");
  }

  @Test
  void aMistakeFromLongAgoHasDoneItsWaiting() {
    assertEquals(2, standing(answer("a", DAY.plusDays(40), true)).passed());
    assertTrue(standing(answer("a", DAY.plusDays(400), true)).isGone());
    assertFalse(
        standing(answer("a", DAY.plusDays(400), false), answer("a", DAY.plusDays(407), true))
            .isGone());
  }

  @Test
  void fiveADayTheCostliestFirstAndFromDifferentGames() {
    List<MyGame> games =
        List.of(
            game("a", DAY, 9, 8, 7, 3), game("b", DAY, 4), game("c", DAY, 6), game("d", null, 20));
    LocalDate today = DAY.plusDays(10);
    Comebacks fresh = new Comebacks(games, List.of(), ZoneOffset.UTC);
    assertEquals(
        List.of("a:20", "c:20", "b:20", "a:30", "a:40"),
        fresh.on(today).stream().map(OldMistake::id).toList());
    assertTrue(fresh.on(DAY.plusDays(6)).isEmpty());
    assertEquals(DAY.plusDays(7), fresh.after(DAY));
    assertEquals(6, fresh.left());
    Comebacks later =
        new Comebacks(
            games,
            List.of(
                answer("a:20", today, true),
                answer("c:20", today, false),
                answer("b:20", today, true)),
            ZoneOffset.UTC);
    assertEquals(List.of("a:30", "a:40"), later.on(today).stream().map(OldMistake::id).toList());
    assertEquals(today.plusDays(1), later.after(today), "the sixth waits for tomorrow");
  }

  @Test
  void aTurnedPositionIsTheSameGameSeenFromElsewhere() {
    StudyQuery position =
        StudyQuery.of(
            new JSONObject()
                .put("initialStones", new JSONArray().put(new JSONArray().put("B").put("D4")))
                .put("moves", new JSONArray().put(new JSONArray().put("W").put("C16")))
                .put("rules", "chinese")
                .put("komi", 7.5)
                .put("boardXSize", 19)
                .put("boardYSize", 19));
    StudyQuery turned = position.turned(BoardSymmetry.FLIP_X, true);
    GoPosition board = turned.position();
    assertEquals(GoPosition.WHITE, board.get(StudyQuery.point("Q4", 19, 19)));
    assertEquals(GoPosition.BLACK, board.get(StudyQuery.point("R16", 19, 19)));
    assertFalse(turned.blackToMove());
    assertTrue(position.blackToMove());
    assertEquals(-7.5, turned.json().getDouble("komi"));
    assertEquals("R16", position.turned("C16", BoardSymmetry.FLIP_X));
    assertEquals("pass", position.turned("pass", BoardSymmetry.ROT_90));
    for (BoardSymmetry turn : BoardSymmetry.values()) {
      assertEquals(
          2,
          java.util.stream.IntStream.range(0, 361)
              .filter(p -> position.turned(turn, false).position().get(p) != GoPosition.EMPTY)
              .count());
    }
  }
}
