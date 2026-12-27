package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StreakTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  /** Days before today. */
  private static List<LocalDate> back(int... days) {
    List<LocalDate> list = new ArrayList<>();
    for (int d : days) list.add(TODAY.minusDays(d));
    return list;
  }

  @Test
  void countsDaysInARowAndStaysAliveUntilTodayIsOver() {
    assertEquals(3, Streak.of(back(2, 1, 0), TODAY).days());
    Streak open = Streak.of(back(3, 2, 1), TODAY);
    assertEquals(3, open.days());
    assertFalse(open.today());
    assertEquals(Streak.Day.OPEN, open.week().get(6));
  }

  @Test
  void oneRestDayIsFreeButDoesNotCount() {
    Streak s = Streak.of(back(4, 3, 1, 0), TODAY);
    assertEquals(4, s.days());
    assertEquals(Streak.Day.REST, s.week().get(4));
    assertTrue(s.today());
  }

  @Test
  void aSecondRestWithinTheWeekEndsTheRow() {
    assertEquals(2, Streak.of(back(6, 5, 3, 1, 0), TODAY).days());
    // a week later another one is free
    assertEquals(9, Streak.of(back(10, 9, 7, 6, 5, 4, 3, 2, 0), TODAY).days());
  }

  @Test
  void twoMissedDaysEndIt() {
    Streak s = Streak.of(back(9, 8, 7, 6, 5, 4, 3), TODAY);
    assertEquals(0, s.days());
    assertEquals(7, s.best());
    assertEquals(Streak.Day.MISSED, s.week().get(5));
  }

  @Test
  void aRestDayIsARestAlsoWhenARowEndedEarlierInTheWeek() {
    // six days ago, then nothing for three days, then a day, a rest and today
    Streak s = Streak.of(back(6, 2, 0), TODAY);
    assertEquals(2, s.days());
    assertEquals(Streak.Day.REST, s.week().get(5), "the row goes on over it");
    assertEquals(Streak.Day.MISSED, s.week().get(3));
    // two rests in one week: the second one is a missed day
    assertEquals(Streak.Day.MISSED, Streak.of(back(5, 3, 1, 0), TODAY).week().get(4));
  }

  @Test
  void nothingPlayedIsNoStreak() {
    Streak s = Streak.of(List.of(), TODAY);
    assertEquals(0, s.days());
    assertEquals(0, s.best());
    assertEquals(7, s.week().size());
  }

  @Test
  void theRowOnEveryDayPlayed() {
    List<Streak.Run> runs = Streak.runs(back(0, 1, 3, 4, 9));
    assertEquals(List.of(1, 1, 2, 3, 4), runs.stream().map(Streak.Run::days).toList());
    assertEquals(TODAY, runs.get(4).day());
  }
}
