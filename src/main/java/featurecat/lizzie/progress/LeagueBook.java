package featurecat.lizzie.progress;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Every league week so far, kept in a file. The tables are dealt once and stay (only stand-ins give
 * up their seats of the running week once there is somebody real); the player's own points always
 * come from their games, so a game added late still counts in the week it was played. The first
 * {@link LeagueWeek#UP} places move up, nobody ever moves down.
 */
public final class LeagueBook {
  private static final Logger LOG = LoggerFactory.getLogger(LeagueBook.class);

  static final String FILE = "leagues.json";

  /** A new player's recent games open with this many past weeks, so there is a story at once. */
  static final int FIRST_WEEKS = 4;

  /** How a finished or running week went. */
  public record Result(LeagueWeek week, int place, int points, int games, boolean up) {}

  private final Path file;
  private final List<LeagueWeek> weeks = new ArrayList<>();
  private String player = "";

  private LeagueBook(Path file) {
    this.file = file;
  }

  public static LeagueBook open(Path folder) {
    LeagueBook book = new LeagueBook(folder.resolve(FILE));
    book.load();
    return book;
  }

  private void load() {
    if (!Files.isRegularFile(file)) return;
    try {
      JSONObject o = new JSONObject(Files.readString(file, StandardCharsets.UTF_8));
      JSONArray list = o.getJSONArray("weeks");
      List<LeagueWeek> read = new ArrayList<>();
      for (int i = 0; i < list.length(); i++) read.add(LeagueWeek.fromJson(list.getJSONObject(i)));
      player = o.optString("player");
      weeks.addAll(read);
    } catch (IOException
        | JSONException
        | IllegalArgumentException
        | java.time.DateTimeException e) {
      LOG.warn("Starting the leagues anew: {} cannot be read", file, e);
    }
  }

  private void save() {
    JSONArray list = new JSONArray();
    for (LeagueWeek w : weeks) list.put(w.toJson());
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(FILE + ".tmp");
      Files.writeString(
          tmp,
          new JSONObject().put("player", player).put("weeks", list).toString(),
          StandardCharsets.UTF_8);
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("Could not save the leagues", e);
    }
  }

  static LocalDate mondayOf(LocalDate day) {
    return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
  }

  /**
   * Deals the tables up to this week and tells how each week stands.
   *
   * @param me the player's id; another player starts a new book
   * @param mine all of the player's games
   * @param level their level now
   * @param keep false while games are still being graded: the tables are only written down once
   *     everybody who could sit at them is known
   * @return every week, oldest first; the last one is this week
   */
  public List<Result> upTo(
      LocalDate today,
      String me,
      double level,
      List<MyGame> mine,
      List<Rival> rivals,
      boolean keep) {
    LocalDate now = mondayOf(today);
    boolean changed = false;
    if (!me.equals(player)) {
      weeks.clear();
      player = me;
      changed = true;
    }
    LocalDate from = now;
    for (int back = FIRST_WEEKS; back > 0; back--) {
      if (playedIn(now.minusWeeks(back), mine)) {
        from = now.minusWeeks(back);
        break;
      }
    }
    if (weeks.isEmpty()) {
      weeks.add(deal(from, League.HUMBLE, level, mine, rivals));
      changed = true;
    }
    // weeks graded after the book was begun
    LocalDate first = weeks.get(0).monday();
    for (LocalDate monday = first.minusWeeks(1); !monday.isBefore(from); ) {
      if (playedIn(monday, mine)) {
        weeks.add(0, deal(monday, League.HUMBLE, level, mine, rivals));
        changed = true;
      }
      monday = monday.minusWeeks(1);
    }
    List<Result> results = results(today, mine);
    while (weeks.get(weeks.size() - 1).monday().isBefore(now)) {
      Result last = results.get(results.size() - 1);
      League next = last.up() ? last.week().league().up() : last.week().league();
      LocalDate monday = last.week().monday().plusWeeks(1);
      // weeks nobody played or looked at are not worth a table
      while (monday.isBefore(now) && !playedIn(monday, mine)) monday = monday.plusWeeks(1);
      weeks.add(deal(monday, next, level, mine, rivals));
      changed = true;
      results = results(today, mine);
    }
    LeagueWeek week = weeks.get(weeks.size() - 1);
    if (week.hasStandIns()) {
      LeagueWeek filled = week.filled(deal(week.monday(), week.league(), level, mine, rivals));
      if (!filled.equals(week)) {
        weeks.set(weeks.size() - 1, filled);
        changed = true;
        results = results(today, mine);
      }
    }
    if (changed && keep) save();
    return results;
  }

  private LeagueWeek deal(
      LocalDate monday, League league, double now, List<MyGame> mine, List<Rival> rivals) {
    double level = levelAt(monday, mine, now);
    return LeagueWeek.deal(monday, league, level, rivals, mine, player.hashCode());
  }

  /** How each week stands; the leagues follow from the places, so late games can still move up. */
  private List<Result> results(LocalDate today, List<MyGame> mine) {
    List<Result> results = new ArrayList<>();
    League league = League.HUMBLE;
    for (LeagueWeek w : weeks) {
      LeagueWeek at = new LeagueWeek(w.monday(), league, w.seats());
      List<LeagueWeek.Line> table = at.table("", 0, mine, today);
      LeagueWeek.Line me = table.stream().filter(LeagueWeek.Line::me).findFirst().orElseThrow();
      boolean up = me.place() <= LeagueWeek.UP && me.games() > 0 && league != League.SPIRIT;
      results.add(new Result(at, me.place(), me.points(), me.games(), up));
      if (up) league = league.up();
    }
    return results;
  }

  private static boolean playedIn(LocalDate monday, List<MyGame> mine) {
    for (MyGame g : mine) {
      if (g.day() != null && !g.day().isBefore(monday) && g.day().isBefore(monday.plusDays(7))) {
        return true;
      }
    }
    return false;
  }

  private static double levelAt(LocalDate day, List<MyGame> mine, double now) {
    double level = Double.NaN;
    for (MyGame g : mine) if (g.day() != null && g.day().isBefore(day)) level = g.after();
    return Double.isNaN(level) ? now : level;
  }
}
