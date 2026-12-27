package featurecat.lizzie.progress;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

/**
 * The player against themself: their days, weeks and months by the points of their games and
 * training.
 */
public final class Records {
  public enum Span {
    DAY,
    WEEK,
    MONTH;

    /** The first day of the span {@code day} lies in. */
    public LocalDate start(LocalDate day) {
      return switch (this) {
        case DAY -> day;
        case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        case MONTH -> day.withDayOfMonth(1);
      };
    }

    public LocalDate end(LocalDate start) {
      return switch (this) {
        case DAY -> start;
        case WEEK -> start.plusDays(6);
        case MONTH -> YearMonth.from(start).atEndOfMonth();
      };
    }

    public LocalDate back(LocalDate start) {
      return switch (this) {
        case DAY -> start.minusDays(1);
        case WEEK -> start.minusDays(7);
        case MONTH -> start.minusMonths(1);
      };
    }
  }

  /**
   * One line of the table.
   *
   * @param place from 1; equal points share the better place
   * @param now whether it is the span that is still going on
   */
  public record Line(int place, LocalDate from, Ledger.Day sum, boolean now) {
    public int points() {
      return sum.work();
    }
  }

  private Records() {}

  /** Every span that brought points, and the one that is going on, most points first. */
  public static List<Line> of(Ledger ledger, Span span, LocalDate today) {
    TreeMap<LocalDate, Ledger.Day> sums = new TreeMap<>();
    LocalDate now = span.start(today);
    sums.put(now, Ledger.Day.NONE);
    ledger
        .days()
        .forEach(
            (d, day) -> {
              // the last of a month can have a month's bonus without anything done on it
              if (day.work() > 0) sums.merge(span.start(d), day, Ledger.Day::plus);
            });
    List<LocalDate> order = new ArrayList<>(sums.keySet());
    order.sort(
        Comparator.comparingInt((LocalDate d) -> -sums.get(d).work())
            .thenComparing(Comparator.reverseOrder()));
    List<Line> lines = new ArrayList<>();
    for (LocalDate d : order) {
      int at = lines.size() + 1;
      if (at > 1 && lines.get(at - 2).points() == sums.get(d).work()) at = lines.get(at - 2).place;
      lines.add(new Line(at, d, sums.get(d), d.equals(now)));
    }
    return lines;
  }

  /**
   * The race of a week against earlier ones: the points up to each weekday.
   *
   * @param now this week up to today
   * @param last last week, or null when there was none
   * @param best the best week before this one when that is another than the last, or null
   * @param bestFrom its Monday
   */
  public record Race(long[] now, long[] last, long[] best, LocalDate bestFrom) {
    /** How far ahead of {@code other} this week is, counted to the same weekday. */
    public long ahead(long[] other) {
      return now[now.length - 1] - other[now.length - 1];
    }
  }

  public static Race race(Ledger ledger, LocalDate today) {
    LocalDate monday = Span.WEEK.start(today);
    LocalDate first = Span.WEEK.start(ledger.since());
    LocalDate before = monday.minusDays(7);
    LocalDate best = null;
    for (Line l : of(ledger, Span.WEEK, today)) {
      if (l.now() || l.points() == 0) continue;
      best = l.from();
      break;
    }
    if (before.equals(best)) best = null;
    return new Race(
        week(ledger, monday, today),
        before.isBefore(first) ? null : week(ledger, before, before.plusDays(6)),
        best == null ? null : week(ledger, best, best.plusDays(6)),
        best);
  }

  private static long[] week(Ledger ledger, LocalDate monday, LocalDate last) {
    long[] sums = new long[(int) java.time.temporal.ChronoUnit.DAYS.between(monday, last) + 1];
    long sum = 0;
    for (int i = 0; i < sums.length; i++) sums[i] = sum += ledger.on(monday.plusDays(i)).work();
    return sums;
  }
}
