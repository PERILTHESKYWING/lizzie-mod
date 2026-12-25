package featurecat.lizzie.progress;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * One month of a player's Go.
 *
 * @param from the level before the month's first game, NaN without games
 * @param to the level after its last one
 * @param change what every game together, later ones included, says the month changed
 * @param changeSd how far that can be off
 * @param best the game with the highest level shown, or null
 * @param scalp the strongest opponent beaten, or null
 * @param days days with a game or training
 * @param points everything earned in the month
 * @param earned the achievements that got further in the month, each with its last step
 */
public record Month(
    YearMonth month,
    List<MyGame> games,
    int won,
    int lost,
    double from,
    double to,
    double change,
    double changeSd,
    MyGame best,
    MyGame scalp,
    int days,
    int points,
    List<Ledger.News> earned) {

  public Month {
    games = List.copyOf(games);
    earned = List.copyOf(earned);
  }

  /** Whether the change is more than luck explains. */
  public boolean certain() {
    return new Change(change, changeSd).certain();
  }

  /**
   * How much a month changed the level.
   *
   * @param by what every game together, later ones included, says; NaN when nothing can be said
   */
  record Change(double by, double sd) {
    /** At least one and a half times its error. */
    boolean certain() {
      return Double.isFinite(by) && Math.abs(by) >= 1.5 * sd;
    }
  }

  static Change change(
      YearMonth month, List<MyGame> games, featurecat.lizzie.rating.SkillTrack track) {
    boolean played = false;
    for (MyGame g : games) {
      played |= g.day() != null && YearMonth.from(g.day()).equals(month);
    }
    var before = track.on(month.atDay(1).toEpochDay() - 1);
    var after = track.on(month.atEndOfMonth().toEpochDay());
    if (before == null || after == null || !played) return new Change(Double.NaN, Double.NaN);
    // the two estimates share most of their games, so their errors largely cancel
    double shared = 0.5;
    double a = before.hindsightSd();
    double b = after.hindsightSd();
    return new Change(
        after.hindsight() - before.hindsight(),
        Math.sqrt(Math.max(0.01, a * a + b * b - 2 * shared * a * b)));
  }

  /** The months the player has games in, newest first. */
  static List<YearMonth> with(List<MyGame> games) {
    TreeSet<YearMonth> months = new TreeSet<>(Comparator.reverseOrder());
    for (MyGame g : games) if (g.day() != null) months.add(YearMonth.from(g.day()));
    return List.copyOf(months);
  }

  static Month of(
      YearMonth month,
      List<MyGame> all,
      Iterable<LocalDate> trained,
      Ledger ledger,
      featurecat.lizzie.rating.SkillTrack track) {
    List<MyGame> games = new ArrayList<>();
    TreeSet<LocalDate> days = new TreeSet<>();
    for (MyGame g : all) {
      if (g.day() == null || !YearMonth.from(g.day()).equals(month)) continue;
      games.add(g);
      days.add(g.day());
    }
    for (LocalDate d : trained) if (YearMonth.from(d).equals(month)) days.add(d);
    int won = 0;
    int lost = 0;
    MyGame best = null;
    MyGame scalp = null;
    for (MyGame g : games) {
      if (g.won()) won++;
      if (g.outcome() < 0) lost++;
      if (best == null || g.shown() > best.shown()) best = g;
      if (g.won()
          && Double.isFinite(g.opponentLevel())
          && (scalp == null || g.opponentLevel() > scalp.opponentLevel())) {
        scalp = g;
      }
    }
    double from = games.isEmpty() ? Double.NaN : games.get(0).before();
    double to = games.isEmpty() ? Double.NaN : games.get(games.size() - 1).after();
    Change change = change(month, games, track);
    return new Month(
        month,
        games,
        won,
        lost,
        from,
        to,
        change.by(),
        change.sd(),
        best,
        scalp,
        days.size(),
        ledger.between(month.atDay(1), month.atEndOfMonth()).work(),
        ledger.best(month));
  }
}
