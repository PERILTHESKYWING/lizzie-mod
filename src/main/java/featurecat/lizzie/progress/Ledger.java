package featurecat.lizzie.progress;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Everything a player has earned since their first day: the points of every day, and how far every
 * achievement is. Nothing in here changes; the {@link Bookkeeper} makes a new one.
 *
 * @param since the first day
 * @param days what each day brought, only days that brought something
 * @param tallies every achievement
 * @param active the days with a game or training, which the row of days is made of
 */
public record Ledger(
    LocalDate since,
    NavigableMap<LocalDate, Day> days,
    Map<Feat, Tally> tallies,
    List<LocalDate> active) {

  /**
   * One day.
   *
   * @param games points from games
   * @param training points from training
   * @param bonus points from achievements
   * @param played games played
   * @param right right answers
   * @param asked questions answered
   */
  public record Day(int games, int training, int bonus, int played, int right, int asked) {
    static final Day NONE = new Day(0, 0, 0, 0, 0, 0);

    /** The points of the day. */
    public int points() {
      return games + training + bonus;
    }

    /**
     * The points without the bonuses: what days and weeks race with, or one star would decide it.
     */
    public int work() {
      return games + training;
    }

    Day plus(Day d) {
      return new Day(
          games + d.games,
          training + d.training,
          bonus + d.bonus,
          played + d.played,
          right + d.right,
          asked + d.asked);
    }
  }

  /**
   * How far an achievement is.
   *
   * @param have what there is, in the achievement's own measure
   * @param steps the steps reached
   */
  public record Tally(Feat feat, int have, List<Reached> steps) {
    public Tally {
      steps = List.copyOf(steps);
    }

    /** Whether the badge is the player's. */
    public boolean earned() {
      return !steps.isEmpty();
    }

    public int stars() {
      return Math.max(0, steps.size() - 1);
    }

    /** The step that is worked on, or {@link Feat#STEPS} when all are reached. */
    public int next() {
      return steps.size();
    }

    /** What the next step asks for, or what the last one did. */
    public int need() {
      return feat.need(Math.min(next(), Feat.STEPS - 1));
    }

    /** How much of the next step is done, from 0 to 1. */
    public double share() {
      if (next() == Feat.STEPS) return 1;
      return Math.max(0, Math.min(1, have / (double) need()));
    }
  }

  /** When a step was reached and what it brought. */
  public record Reached(LocalDate day, int bonus) {}

  /**
   * Something the player has not been told yet: a step, or a new title when {@code feat} is null.
   */
  public record News(Feat feat, int step, int bonus, LocalDate day, Title title) {
    static News of(Feat feat, int step, int bonus, LocalDate day) {
      return new News(feat, step, bonus, day, null);
    }

    static News of(Title title) {
      return new News(null, 0, 0, null, title);
    }
  }

  public Ledger {
    days = Collections.unmodifiableNavigableMap(new TreeMap<>(days));
    tallies = Collections.unmodifiableMap(new EnumMap<>(tallies));
    active = List.copyOf(active);
  }

  /** A book nothing has been earned in yet. */
  public static Ledger empty(LocalDate since) {
    Map<Feat, Tally> tallies = new EnumMap<>(Feat.class);
    for (Feat f : Feat.values()) tallies.put(f, new Tally(f, 0, List.of()));
    return new Ledger(since, new TreeMap<>(), tallies, List.of());
  }

  public long points() {
    long sum = 0;
    for (Day d : days.values()) sum += d.points();
    return sum;
  }

  /** The day the points came to {@code points}, or null while they have not. */
  public LocalDate reached(long points) {
    long sum = 0;
    for (Map.Entry<LocalDate, Day> d : days.entrySet()) {
      sum += d.getValue().points();
      if (sum >= points) return d.getKey();
    }
    return points <= 0 ? since : null;
  }

  public Title title() {
    return Title.of(points());
  }

  public Day on(LocalDate day) {
    return days.getOrDefault(day, Day.NONE);
  }

  /** Everything between two days, both included. */
  public Day between(LocalDate from, LocalDate to) {
    Day sum = Day.NONE;
    if (from.isAfter(to)) return sum;
    for (Day d : days.subMap(from, true, to, true).values()) sum = sum.plus(d);
    return sum;
  }

  public Tally tally(Feat feat) {
    return tallies.get(feat);
  }

  /** Badges the player has. */
  public int badges() {
    return (int) tallies.values().stream().filter(Tally::earned).count();
  }

  public int stars() {
    return tallies.values().stream().mapToInt(Tally::stars).sum();
  }

  /** The step reached last, or null. */
  public News latest() {
    News latest = null;
    for (Tally t : tallies.values()) {
      for (int i = 0; i < t.steps().size(); i++) {
        Reached r = t.steps().get(i);
        if (latest == null
            || r.day().isAfter(latest.day())
            || (r.day().equals(latest.day()) && r.bonus() > latest.bonus())) {
          latest = News.of(t.feat(), i, r.bonus(), r.day());
        }
      }
    }
    return latest;
  }

  /** The furthest step of each achievement that was taken in a month, in their order. */
  public List<News> best(YearMonth month) {
    Map<Feat, News> best = new EnumMap<>(Feat.class);
    for (News n : in(month)) best.put(n.feat(), n);
    return List.copyOf(best.values());
  }

  /** The steps reached in a month, in the order of the achievements. */
  public List<News> in(YearMonth month) {
    List<News> found = new ArrayList<>();
    for (Tally t : tallies.values()) {
      for (int i = 0; i < t.steps().size(); i++) {
        Reached r = t.steps().get(i);
        if (YearMonth.from(r.day()).equals(month)) {
          found.add(News.of(t.feat(), i, r.bonus(), r.day()));
        }
      }
    }
    return found;
  }

  /**
   * The achievements closest to their next step, of those that have begun; one that only repeats
   * what another says is left out.
   */
  public List<Tally> closest(int most) {
    List<Tally> open = new ArrayList<>();
    for (Tally t : tallies.values()) {
      if (t.feat().hidden() || t.next() == Feat.STEPS || t.have() == 0) continue;
      open.add(t);
    }
    open.sort(java.util.Comparator.comparingDouble((Tally t) -> -t.share()));
    // nothing begun yet: the first ones of each kind
    for (Feat f : List.of(Feat.PUZZLES, Feat.PLAYED, Feat.DAYS_ROW, Feat.READ, Feat.GRILL)) {
      if (open.size() >= most) break;
      Tally t = tallies.get(f);
      if (!open.contains(t) && t.next() < Feat.STEPS) open.add(t);
    }
    return List.copyOf(open.subList(0, Math.min(most, open.size())));
  }
}
