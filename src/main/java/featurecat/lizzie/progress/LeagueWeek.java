package featurecat.lizzie.progress;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * One week at a league table: the player and nine others. The others are players of the library at
 * about the same level, and what they score is a run of their real games, dealt out over the week;
 * where there are too few of them, the player meets themselves, as they played in earlier weeks.
 * Only the best {@link #COUNTED} games of a week count, so the table asks for good games, not many.
 *
 * @param monday the week's first day
 * @param league the league it is played in
 * @param seats the nine others
 */
public record LeagueWeek(LocalDate monday, League league, List<Seat> seats) {
  public static final int TABLE = 10;
  public static final int COUNTED = 5;

  /** Places that move up a league. */
  public static final int UP = 3;

  /** Graded games a player of the library needs to sit at a table. */
  public static final int RIVAL_GAMES = 6;

  /** Games the player needs in an earlier week to meet themselves in it. */
  static final int SELF_GAMES = 2;

  /**
   * One of the others.
   *
   * @param name their name, or "" for a stand-in, who is only a level, and for the player
   * @param self the Monday of the earlier week when this is the player themselves, or null
   */
  public record Seat(String name, double level, List<Game> games, LocalDate self) {
    public Seat {
      games = List.copyOf(games);
    }

    /** Whether nobody real sits here. */
    public boolean standIn() {
      return self == null && name.isEmpty();
    }

    /** Their points up to and including {@code day}. */
    public int points(LocalDate monday, LocalDate day) {
      List<Integer> played = new ArrayList<>();
      for (Game g : games) if (!monday.plusDays(g.day).isAfter(day)) played.add(g.points);
      return best(played);
    }
  }

  /**
   * @param day days after Monday
   * @param against the opponent in the real game, "" for a stand-in
   */
  public record Game(int day, int points, boolean won, String against) {}

  /**
   * A line of the table.
   *
   * @param self the Monday of the player's own earlier week, or null
   */
  public record Line(
      int place,
      String name,
      double level,
      int points,
      int games,
      boolean me,
      LocalDate self) {}

  public LeagueWeek {
    seats = List.copyOf(seats);
  }

  public LocalDate sunday() {
    return monday.plusDays(6);
  }

  /** The points of a week with these games. */
  static int best(List<Integer> points) {
    return points.stream()
        .sorted(Comparator.reverseOrder())
        .limit(COUNTED)
        .mapToInt(Integer::intValue)
        .sum();
  }

  /**
   * Sets up the table of a week.
   *
   * @param level the player's own level
   * @param rivals everyone else in the library
   * @param mine all of the player's games, oldest first
   * @param seed fixed for a player, so the same week always deals the same table
   */
  static LeagueWeek deal(
      LocalDate monday,
      League league,
      double level,
      List<Rival> rivals,
      List<MyGame> mine,
      long seed) {
    Random random = new Random(seed * 31 + monday.toEpochDay() * 1_000_003L);
    random.nextInt(); // consecutive seeds start alike
    List<Rival> near = new ArrayList<>();
    for (Rival r : rivals) if (r.games().size() >= RIVAL_GAMES) near.add(r);
    near.sort(Comparator.comparingDouble((Rival r) -> Math.abs(r.level() - level)));
    near = new ArrayList<>(near.subList(0, Math.min(near.size(), 3 * (TABLE - 1))));
    Collections.shuffle(near, random);
    // The higher the league, the longer the run of games the others pick their best five from.
    int run = COUNTED + league.ordinal();
    List<Seat> seats = new ArrayList<>();
    for (Rival r : near.subList(0, Math.min(near.size(), TABLE - 1))) {
      int games = Math.min(run, r.games().size());
      int from = random.nextInt(r.games().size() - games + 1);
      List<Game> dealt = new ArrayList<>();
      for (Rival.Game g : r.games().subList(from, from + games)) {
        dealt.add(new Game(random.nextInt(7), g.points(), g.won(), g.against()));
      }
      seats.add(new Seat(r.name(), r.level(), inOrder(dealt), null));
    }
    List<Seat> selves = selves(monday, league, mine);
    Collections.shuffle(selves, random);
    seats.addAll(selves.subList(0, Math.min(selves.size(), TABLE - 1 - seats.size())));
    while (seats.size() < TABLE - 1) {
      double other = level + 1.2 * random.nextGaussian();
      List<Game> dealt = new ArrayList<>();
      for (int i = 0; i < run; i++) {
        boolean won = random.nextBoolean();
        double shown =
            other + featurecat.lizzie.rating.SkillModel.spread(other) * random.nextGaussian();
        dealt.add(new Game(random.nextInt(7), Points.of(shown, other, won ? 1 : -1), won, ""));
      }
      seats.add(new Seat("", other, inOrder(dealt), null));
    }
    return new LeagueWeek(monday, league, seats);
  }

  /** The player as they were in each week before this one; higher leagues leave out weak weeks. */
  private static List<Seat> selves(LocalDate monday, League league, List<MyGame> mine) {
    java.util.Map<LocalDate, List<MyGame>> weeks = new java.util.TreeMap<>();
    for (MyGame g : mine) {
      if (g.day() != null && g.day().isBefore(monday)) {
        weeks.computeIfAbsent(LeagueBook.mondayOf(g.day()), k -> new ArrayList<>()).add(g);
      }
    }
    List<Seat> selves = new ArrayList<>();
    weeks.forEach(
        (from, played) -> {
          if (played.size() < SELF_GAMES) return;
          List<Game> games = new ArrayList<>();
          for (MyGame g : played) {
            int day = (int) java.time.temporal.ChronoUnit.DAYS.between(from, g.day());
            games.add(new Game(day, g.points(), g.won(), g.opponent()));
          }
          selves.add(new Seat("", played.get(played.size() - 1).after(), inOrder(games), from));
        });
    selves.sort(Comparator.comparingInt((Seat s) -> -s.points(s.self, s.self.plusDays(6))));
    int keep = (int) Math.ceil(selves.size() * (1 - league.ordinal() / 12.0));
    return new ArrayList<>(selves.subList(0, keep));
  }

  /** This table with real players in the seats of stand-ins, taken from {@code dealt}. */
  LeagueWeek filled(LeagueWeek dealt) {
    List<Seat> next = new ArrayList<>();
    for (Seat s : dealt.seats) if (!s.standIn() && !holds(s)) next.add(s);
    List<Seat> all = new ArrayList<>();
    for (Seat s : seats) all.add(s.standIn() && !next.isEmpty() ? next.remove(0) : s);
    return new LeagueWeek(monday, league, all);
  }

  private boolean holds(Seat seat) {
    for (Seat s : seats) {
      if (!s.standIn() && s.name.equals(seat.name) && java.util.Objects.equals(s.self, seat.self))
        return true;
    }
    return false;
  }

  boolean hasStandIns() {
    return seats.stream().anyMatch(Seat::standIn);
  }

  private static List<Game> inOrder(List<Game> games) {
    games.sort(Comparator.comparingInt(Game::day));
    return games;
  }

  /**
   * The table as it stands at the end of {@code day}.
   *
   * @param mine the player's games of this week, any order
   */
  public List<Line> table(String me, double level, List<MyGame> mine, LocalDate day) {
    List<Integer> points = new ArrayList<>();
    for (MyGame g : mine) {
      if (g.day() != null && !g.day().isBefore(monday) && !g.day().isAfter(min(day, sunday()))) {
        points.add(g.points());
      }
    }
    List<Line> lines = new ArrayList<>();
    lines.add(new Line(0, me, level, best(points), points.size(), true, null));
    for (Seat s : seats) {
      int games = 0;
      for (Game g : s.games) if (!monday.plusDays(g.day).isAfter(day)) games++;
      lines.add(new Line(0, s.name, s.level, s.points(monday, day), games, false, s.self));
    }
    // a tie goes to the player
    lines.sort(
        Comparator.comparingInt((Line l) -> -l.points)
            .thenComparing(l -> !l.me)
            .thenComparing(Line::name));
    List<Line> placed = new ArrayList<>();
    for (Line l : lines) {
      placed.add(new Line(placed.size() + 1, l.name, l.level, l.points, l.games, l.me, l.self));
    }
    return placed;
  }

  private static LocalDate min(LocalDate a, LocalDate b) {
    return a.isBefore(b) ? a : b;
  }

  JSONObject toJson() {
    JSONArray all = new JSONArray();
    for (Seat s : seats) {
      JSONArray games = new JSONArray();
      for (Game g : s.games) {
        games.put(new JSONArray().put(g.day).put(g.points).put(g.won).put(g.against));
      }
      JSONObject seat = new JSONObject();
      seat.put("name", s.name).put("level", s.level).put("games", games);
      if (s.self != null) seat.put("self", s.self.toString());
      all.put(seat);
    }
    return new JSONObject()
        .put("monday", monday.toString())
        .put("league", league.name())
        .put("seats", all);
  }

  static LeagueWeek fromJson(JSONObject o) {
    List<Seat> seats = new ArrayList<>();
    JSONArray all = o.getJSONArray("seats");
    for (int i = 0; i < all.length(); i++) {
      JSONObject s = all.getJSONObject(i);
      List<Game> games = new ArrayList<>();
      JSONArray list = s.getJSONArray("games");
      for (int k = 0; k < list.length(); k++) {
        JSONArray g = list.getJSONArray(k);
        games.add(new Game(g.getInt(0), g.getInt(1), g.getBoolean(2), g.getString(3)));
      }
      LocalDate self = s.has("self") ? LocalDate.parse(s.getString("self")) : null;
      seats.add(new Seat(s.getString("name"), s.getDouble("level"), games, self));
    }
    return new LeagueWeek(
        LocalDate.parse(o.getString("monday")), League.valueOf(o.getString("league")), seats);
  }
}
