package featurecat.lizzie.progress;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

/**
 * Days in a row with a game or some training. One free day in any seven is a rest and does not
 * break the row, but it does not count either.
 *
 * @param days days played in the current row, today included when something was done today
 * @param best the longest row ever
 * @param today whether something was done today
 * @param week the last seven days, oldest first, ending today
 */
public record Streak(int days, int best, boolean today, List<Day> week) {
  /** What a day was. */
  public enum Day {
    PLAYED,
    REST,
    MISSED,
    /** Today, with nothing done yet. */
    OPEN
  }

  /** Days before another rest is free. */
  static final int REST_EVERY = 7;

  public Streak {
    week = List.copyOf(week);
  }

  public static Streak of(Collection<LocalDate> played, LocalDate today) {
    TreeSet<LocalDate> days = new TreeSet<>(played);
    days.removeIf(d -> d.isAfter(today));
    int run = 0;
    int best = 0;
    LocalDate last = null;
    LocalDate rest = null;
    for (LocalDate d : days) {
      if (last == null || !joins(last, d, rest)) {
        run = 1;
        rest = null;
      } else {
        if (d.isAfter(last.plusDays(1))) rest = last.plusDays(1);
        run++;
      }
      best = Math.max(best, run);
      last = d;
    }
    // the row is alive while today, or a rest day before it, can still be joined
    boolean alive = last != null && (last.equals(today) || joins(last, today, rest));
    boolean doneToday = today.equals(last);
    List<Day> week = new ArrayList<>();
    for (int back = 6; back >= 0; back--) {
      LocalDate d = today.minusDays(back);
      if (days.contains(d)) week.add(Day.PLAYED);
      else if (back == 0) week.add(Day.OPEN);
      else
        week.add(days.contains(d.minusDays(1)) && bridged(days, d, today) ? Day.REST : Day.MISSED);
    }
    return new Streak(alive ? run : 0, best, doneToday, week);
  }

  /** How long the row was on every day played, oldest first. */
  static List<Run> runs(Collection<LocalDate> played) {
    List<Run> runs = new ArrayList<>();
    LocalDate last = null;
    LocalDate rest = null;
    int run = 0;
    for (LocalDate d : new TreeSet<>(played)) {
      if (last == null || !joins(last, d, rest)) {
        run = 1;
        rest = null;
      } else {
        if (d.isAfter(last.plusDays(1))) rest = last.plusDays(1);
        run++;
      }
      runs.add(new Run(d, run));
      last = d;
    }
    return runs;
  }

  record Run(LocalDate day, int days) {}

  /** Whether {@code next} goes on with the row that ended on {@code last}. */
  private static boolean joins(LocalDate last, LocalDate next, LocalDate rest) {
    if (!next.isAfter(last.plusDays(1))) return true;
    if (next.isAfter(last.plusDays(2))) return false;
    return rest == null || !last.plusDays(1).isBefore(rest.plusDays(REST_EVERY));
  }

  private static boolean bridged(TreeSet<LocalDate> days, LocalDate gap, LocalDate today) {
    if (!days.contains(gap.plusDays(1)) && !gap.plusDays(1).equals(today)) return false;
    for (int back = 1; back < REST_EVERY; back++) {
      LocalDate d = gap.minusDays(back);
      if (!days.contains(d) && days.contains(d.minusDays(1))) return false;
    }
    return true;
  }
}
