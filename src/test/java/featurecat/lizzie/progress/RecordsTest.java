package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class RecordsTest {
  private static final LocalDate MONDAY = LocalDate.of(2026, 12, 21);

  static Ledger ledger(LocalDate since, Object... dayAndPoints) {
    TreeMap<LocalDate, Ledger.Day> days = new TreeMap<>();
    for (int i = 0; i < dayAndPoints.length; i += 2) {
      days.put(
          (LocalDate) dayAndPoints[i], new Ledger.Day((int) dayAndPoints[i + 1], 0, 0, 1, 0, 0));
    }
    return new Ledger(since, days, Ledger.empty(since).tallies(), List.of());
  }

  @Test
  void ownWeeksByPoints() {
    Ledger l =
        ledger(
            MONDAY.minusDays(20),
            MONDAY.minusDays(20),
            500,
            MONDAY.minusDays(14),
            4000,
            MONDAY.minusDays(9),
            900,
            MONDAY,
            500);
    List<Records.Line> weeks = Records.of(l, Records.Span.WEEK, MONDAY.plusDays(2));
    assertEquals(3, weeks.size());
    assertEquals(4900, weeks.get(0).points());
    assertEquals(MONDAY.minusDays(14), weeks.get(0).from());
    assertEquals(2, weeks.get(1).place());
    assertTrue(weeks.get(1).now());
    assertEquals(2, weeks.get(2).place(), "as many points share the place");
  }

  @Test
  void aSpanWithoutPointsYetIsStillThere() {
    List<Records.Line> days = Records.of(Ledger.empty(MONDAY), Records.Span.DAY, MONDAY);
    assertEquals(1, days.size());
    assertTrue(days.get(0).now());
  }

  @Test
  void aDayWithNothingButABonusIsNoRecord() {
    TreeMap<LocalDate, Ledger.Day> days = new TreeMap<>();
    days.put(MONDAY.minusDays(9), new Ledger.Day(1500, 0, 500, 1, 0, 0));
    days.put(MONDAY.minusDays(7), new Ledger.Day(0, 0, 1000, 0, 0, 0)); // a month that went up
    Ledger l = new Ledger(MONDAY.minusDays(9), days, Ledger.empty(MONDAY).tallies(), List.of());
    List<Records.Line> lines = Records.of(l, Records.Span.DAY, MONDAY);
    assertEquals(
        List.of(MONDAY.minusDays(9), MONDAY), lines.stream().map(Records.Line::from).toList());
  }

  @Test
  void theWeekRacesTheLastAndTheBest() {
    Ledger l =
        ledger(
            MONDAY.minusDays(20),
            MONDAY.minusDays(14),
            4000,
            MONDAY.minusDays(6),
            300,
            MONDAY.minusDays(3),
            2000,
            MONDAY,
            500,
            MONDAY.plusDays(1),
            100);
    Records.Race race = Records.race(l, MONDAY.plusDays(1));
    assertArrayEquals(new long[] {500, 600}, race.now());
    assertArrayEquals(new long[] {0, 300, 300, 300, 2300, 2300, 2300}, race.last());
    assertEquals(4000, race.best()[0]);
    assertEquals(MONDAY.minusDays(14), race.bestFrom());
    assertEquals(300, race.ahead(race.last()));
    Records.Race first = Records.race(ledger(MONDAY), MONDAY.plusDays(3));
    assertNull(first.last());
    assertNull(first.best());
  }

  @Test
  void barsFillTheTimeWithoutGaps() {
    LocalDate from = MONDAY.minusDays(100);
    List<Trend.Bar> bars =
        Trend.bars(ledger(from, MONDAY, 700), List.of(), from, MONDAY.plusDays(1));
    assertEquals(MONDAY.minusDays(105), bars.get(0).from());
    for (int i = 1; i < bars.size(); i++) {
      assertEquals(bars.get(i - 1).to().plusDays(1), bars.get(i).from());
    }
    assertEquals(700, bars.get(bars.size() - 1).earned().points());
    assertEquals(Records.Span.DAY, Trend.span(MONDAY.minusDays(30), MONDAY));
    assertEquals(Records.Span.MONTH, Trend.span(MONDAY.minusDays(900), MONDAY));
  }
}
