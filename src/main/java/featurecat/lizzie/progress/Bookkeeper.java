package featurecat.lizzie.progress;

import featurecat.lizzie.practice.PuzzleRating;
import featurecat.lizzie.practice.Staircase;
import featurecat.lizzie.rating.GameStory;
import featurecat.lizzie.rating.SkillModel;
import featurecat.lizzie.rating.SkillTrack;
import featurecat.lizzie.study.AnswerLog.Answer;
import featurecat.lizzie.study.StudyRank;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Enters games into a {@link Book} and works out what they and the training have earned. */
final class Bookkeeper {
  /** A position that was solved earns again after so many days. */
  static final int AGAIN_DAYS = 7;

  /** Games before a level is settled, and games in a row it has to stay up for a climbed rank. */
  static final int SETTLED_GAMES = 5;

  static final double SETTLED_SD = 1.0;

  static final double COMEBACK = 0.10;

  /** Points a clean game never loses with one move, over at least this many own moves. */
  static final double CLEAN_LOSS = 4;

  static final int CLEAN_MOVES = 60;

  /** The same for the endgame alone. */
  static final double ENDGAME_LOSS = 2;

  static final int ENDGAME_MOVES = 15;

  static final int MARATHON_MOVES = 280;

  /** Days with a game or training that make a month a full one. */
  static final int FULL_MONTH = 15;

  /** Kinds of things done in one day that make it an all-round one. */
  static final int KINDS = 4;

  /** Rated puzzles before the climb of the puzzle rating is measured. */
  static final int RATED_PUZZLES = 20;

  /** Puzzle rating points in a rank. */
  static final int PUZZLE_RANK = 75;

  /** The longest line the reading drill asks for. */
  private static final int LONGEST_LINE = 30;

  /** How three minutes of puzzles went, in the answer log. */
  private static final String RUSH_RESULT = "rush-result";

  record Result(Ledger ledger, List<Ledger.News> news) {}

  private Bookkeeper() {}

  // ---- games go in

  /**
   * Enters the games since the first day that are not in the book yet.
   *
   * @param games all the player's games, oldest first
   */
  static void enter(Book book, List<MyGame> games, SkillTrack track, LocalDate today) {
    Map<String, Integer> last = new HashMap<>();
    Set<String> here = games.stream().map(Bookkeeper::key).collect(Collectors.toSet());
    for (MyGame g : games) {
      String opponent = g.opponent().toLowerCase(Locale.ROOT);
      if (counts(g, book.since, today)) {
        String key = key(g);
        if (!book.games.containsKey(key)) {
          book.games.keySet().removeIf(k -> !here.contains(k) && shorter(k, key));
          boolean revenge = g.won() && last.getOrDefault(opponent, 0) < 0;
          Set<Feat> marks = marks(g);
          if (revenge) marks.add(Feat.REVENGE);
          book.games.put(
              key, new Book.Game(key, g.day(), g.outcome(), g.opponent(), g.points(), marks));
        }
      }
      if (g.outcome() != 0) last.put(opponent, g.outcome());
    }
    climb(book, games, track);
    for (YearMonth m = YearMonth.from(book.since.minusDays(1)).plusMonths(1);
        m.isBefore(YearMonth.from(today));
        m = m.plusMonths(1)) {
      if (book.stronger.contains(m)) continue;
      Month.Change change = Month.change(m, games, track);
      if (change.certain() && change.by() > 0) book.stronger.add(m);
    }
  }

  /**
   * Takes a game out again: it was entered with a wrong date, or did not belong here. What was
   * reached from its day on goes too, and comes back with the next account where it was earned
   * without it.
   */
  static void leave(Book book, MyGame g) {
    if (book.games.remove(key(g)) == null) return;
    book.climbs.removeIf(g.day()::equals);
    for (List<Book.Step> steps : book.steps.values()) {
      steps.removeIf(s -> !s.day().isBefore(g.day()));
    }
  }

  private static boolean counts(MyGame g, LocalDate since, LocalDate today) {
    // a record from the time zone next door may already be from tomorrow
    return g.day() != null && !g.day().isBefore(since) && !g.day().isAfter(today.plusDays(1));
  }

  /**
   * Whether one key is that of the same game, written down before it was over: a fuller record
   * takes the place of the shorter one in the library, and so it does in the book.
   */
  private static boolean shorter(String one, String full) {
    int[] a = ends(one);
    int[] b = ends(full);
    if (!one.substring(0, a[0]).equals(full.substring(0, b[0]))) return false;
    String result = one.substring(a[0] + 1, a[1]);
    return (result.isEmpty() || result.equals(full.substring(b[0] + 1, b[1])))
        && Integer.parseInt(one.substring(a[1] + 1)) <= Integer.parseInt(full.substring(b[1] + 1));
  }

  /** Where the result begins in a key, and where the number of moves does. */
  private static int[] ends(String key) {
    int moves = key.lastIndexOf('|');
    return new int[] {key.lastIndexOf('|', moves - 1), moves};
  }

  static String key(MyGame g) {
    return g.day()
        + "|"
        + (g.black() ? "B" : "W")
        + "|"
        + g.opponent()
        + "|"
        + g.result()
        + "|"
        + g.rating().totalMoves();
  }

  static Set<Feat> marks(MyGame g) {
    Set<Feat> marks = EnumSet.noneOf(Feat.class);
    double above = g.opponentKnown() - g.before();
    if (g.won() && above >= 1) marks.add(Feat.STRONGER);
    if (g.won() && above >= 2.5) marks.add(Feat.DRAGON);
    if (g.won() && half(g.result())) marks.add(Feat.HALF_POINT);
    if (counted(g.result())) marks.add(Feat.COUNTED);
    if (g.outcome() == 0 && drawn(g.result())) marks.add(Feat.JIGO);
    if (g.shown() - g.before() >= SkillModel.spread(g.before())) marks.add(Feat.ABOVE);
    if (g.rating().totalMoves() >= MARATHON_MOVES) marks.add(Feat.MARATHON);
    GameStory story = g.rating().story();
    if (story == null) return marks;
    // the whole game was judged, so its end is known too
    boolean whole = story.moves() == g.rating().totalMoves();
    if (g.won() && story.lowest(g.black()) <= COMEBACK) marks.add(Feat.COMEBACK);
    if (g.won() && whole && worst(story, g.black(), 1, CLEAN_MOVES) < CLEAN_LOSS) {
      marks.add(Feat.CLEAN);
    }
    if (worst(story, g.black(), GameStory.MIDDLE + 1, ENDGAME_MOVES) < ENDGAME_LOSS) {
      marks.add(Feat.ENDGAME);
    }
    if (g.won() && whole && ledAllTheWay(story, g.black())) marks.add(Feat.WIRE);
    return marks;
  }

  /**
   * The most points one own move lost from move {@code from} on; endless when fewer than {@code
   * least} own moves are known.
   */
  private static double worst(GameStory story, boolean black, int from, int least) {
    double worst = 0;
    int own = 0;
    for (int i = from; i <= story.moves(); i++) {
      double loss = story.loss(i);
      // records without handicap start with Black
      if (Double.isNaN(loss) || (i % 2 == 1) != black) continue;
      own++;
      worst = Math.max(worst, loss);
    }
    return own < least ? Double.POSITIVE_INFINITY : worst;
  }

  /** From move 30 on the player was never behind, in a game of at least 120 moves. */
  private static boolean ledAllTheWay(GameStory story, boolean black) {
    if (story.moves() < 120) return false;
    for (int i = 30; i <= story.moves(); i++) {
      double w = story.winrate(black, i);
      if (!Double.isNaN(w) && w < 0.5) return false;
    }
    return true;
  }

  /** Won by half a point, or by a quarter of a stone in Chinese counting. */
  static boolean half(String result) {
    if (result == null) return false;
    String r = result.trim().toUpperCase(Locale.ROOT);
    return r.matches("[BW]\\+0?\\.(5|50|25)") || r.contains("半目") || r.contains("1/4子");
  }

  /** Decided by counting the board, not by resigning or the clock. */
  static boolean counted(String result) {
    if (result == null) return false;
    String r = result.trim().toUpperCase(Locale.ROOT);
    return r.matches("[BW]\\+[0-9]*\\.?[0-9]+") || r.matches(".*[0-9半]\\s*[子目].*") || drawn(r);
  }

  static boolean drawn(String result) {
    if (result == null) return false;
    String r = result.trim().toUpperCase(Locale.ROOT);
    return Set.of("0", "DRAW", "JIGO", "B+0", "W+0", "和棋", "和局", "持碁").contains(r);
  }

  /** The ranks climbed above the level of the first day; each has to be held for some games. */
  private static void climb(Book book, List<MyGame> games, SkillTrack track) {
    if (track.points().size() < SETTLED_GAMES) return;
    SkillTrack.Point start = track.on(book.since.toEpochDay() - 1);
    double from = (start != null ? start : track.points().get(SETTLED_GAMES - 1)).hindsight();
    for (int n = SETTLED_GAMES; n <= games.size(); n++) {
      MyGame g = games.get(n - 1);
      if (g.day() == null || g.day().isBefore(book.since) || g.sd() > SETTLED_SD) continue;
      double held = Double.POSITIVE_INFINITY;
      for (MyGame m : games.subList(n - SETTLED_GAMES, n)) held = Math.min(held, m.after());
      while (held >= from + book.climbs.size() + 1) book.climbs.add(g.day());
    }
  }

  // ---- the account

  /**
   * Works out what everything in the book and the answers has earned, and puts the steps that are
   * new into the book.
   *
   * @param answers every answer ever given, oldest first
   * @param trained days of training that left no answer
   */
  static Result account(
      Book book, List<Answer> answers, Collection<LocalDate> trained, ZoneId zone) {
    Count count = new Count(book.since);
    List<Book.Game> games = new ArrayList<>(book.games.values());
    games.sort(java.util.Comparator.comparing(Book.Game::day)); // keeps the order of a day
    count.games(games);
    count.answers(answers, zone);
    TreeSet<LocalDate> active = new TreeSet<>(count.kinds.keySet());
    for (LocalDate d : trained) if (!d.isBefore(book.since)) active.add(d);
    count.habits(active);
    for (LocalDate d : book.climbs) count.of(Feat.CLIMB).add(d);
    for (YearMonth m : book.stronger) count.of(Feat.MONTH_UP).add(m.atEndOfMonth());

    List<Ledger.News> news = new ArrayList<>();
    Map<Feat, Ledger.Tally> tallies = new EnumMap<>(Feat.class);
    for (Feat f : Feat.values()) {
      List<LocalDate> times = count.of(f);
      List<Book.Step> steps = book.steps.computeIfAbsent(f, k -> new ArrayList<>());
      for (int i = steps.size(); i < f.reached(times.size()); i++) {
        LocalDate day = times.get(f.need(i) - 1);
        steps.add(new Book.Step(day, f.bonus(i)));
        news.add(Ledger.News.of(f, i, f.bonus(i), day));
      }
      int had = steps.isEmpty() ? 0 : f.need(steps.size() - 1);
      List<Ledger.Reached> reached = new ArrayList<>();
      for (Book.Step s : steps) {
        reached.add(new Ledger.Reached(s.day(), s.bonus()));
        count.day(s.day(), new Ledger.Day(0, 0, s.bonus(), 0, 0, 0));
      }
      tallies.put(f, new Ledger.Tally(f, Math.max(times.size(), had), reached));
    }
    Ledger ledger = new Ledger(book.since, count.days, tallies, List.copyOf(active));
    int title = ledger.title().ordinal();
    if (title > book.title) {
      book.title = title;
      news.add(Ledger.News.of(ledger.title()));
    }
    return new Result(ledger, List.copyOf(news));
  }

  /** The counting: for every achievement the days it was done, or its best grew by one. */
  private static final class Count {
    final LocalDate since;
    final TreeMap<LocalDate, Ledger.Day> days = new TreeMap<>();

    /** What was done on each day: a game, or a kind of training. */
    final Map<LocalDate, Set<Object>> kinds = new HashMap<>();

    private final Map<Feat, List<LocalDate>> times = new EnumMap<>(Feat.class);

    Count(LocalDate since) {
      this.since = since;
    }

    List<LocalDate> of(Feat feat) {
      return times.computeIfAbsent(feat, k -> new ArrayList<>());
    }

    void day(LocalDate day, Ledger.Day more) {
      days.merge(day, more, Ledger.Day::plus);
    }

    private void done(LocalDate day, Object kind) {
      kinds.computeIfAbsent(day, k -> new java.util.HashSet<>()).add(kind);
    }

    /** A best that is {@code value} now. */
    private void best(Feat feat, int value, LocalDate day) {
      List<LocalDate> t = of(feat);
      while (t.size() < value) t.add(day);
    }

    void games(List<Book.Game> games) {
      int row = 0;
      Map<String, Integer> met = new HashMap<>();
      for (Book.Game g : games) {
        day(g.day(), new Ledger.Day(g.points(), 0, 0, 1, 0, 0));
        done(g.day(), "game");
        of(Feat.PLAYED).add(g.day());
        if (g.won()) of(Feat.WINS).add(g.day());
        row = g.won() ? row + 1 : g.outcome() < 0 ? 0 : row;
        best(Feat.WIN_ROW, row, g.day());
        if (!g.opponent().isBlank()) {
          int n = met.merge(g.opponent().toLowerCase(Locale.ROOT), 1, Integer::sum);
          best(Feat.RIVAL, n, g.day());
        }
        for (Feat f : g.marks()) of(f).add(g.day());
      }
    }

    void answers(List<Answer> answers, ZoneId zone) {
      Map<String, Instant> earned = new HashMap<>();
      Staircase stairs = new Staircase(1, LONGEST_LINE);
      PuzzleRating rating = new PuzzleRating(PuzzleRating.of(StudyRank.dan(1)), 300, 0);
      double from = Double.NaN;
      int rated = 0;
      int row = 0;
      for (Answer a : answers) {
        LocalDate day = LocalDate.ofInstant(a.at(), zone);
        boolean in = !day.isBefore(since);
        if (a.kind().equals(RUSH_RESULT)) {
          if (in) best(Feat.RUSH, a.level(), day);
          continue;
        }
        Training t = Training.of(a);
        if (t == null) continue;
        if (t == Training.PUZZLE) {
          // the rating of the first day is known from the puzzles before it
          if (++rated == RATED_PUZZLES + 1) row = 0;
          if (rated > RATED_PUZZLES && in && Double.isNaN(from)) from = rating.value();
          rating = rating.answered(a.level(), a.ok());
        }
        if (!in) continue;
        done(day, t == Training.FOX ? Training.BOSS : t);
        int points = t.points(a);
        boolean fresh = true;
        if (points > 0 && !a.position().isEmpty()) {
          // a fight that was lost has not used up what winning it is worth
          String key = t + "|" + a.position() + (a.ok() ? "" : "|lost");
          Instant before = earned.get(key);
          fresh = before == null || ChronoUnit.HOURS.between(before, a.at()) >= 24 * AGAIN_DAYS;
          if (fresh) earned.put(key, a.at());
          else points = t.again(points);
        }
        boolean question = t.isQuestion();
        day(day, new Ledger.Day(0, points, 0, 0, question && a.ok() ? 1 : 0, question ? 1 : 0));
        if (t == Training.PUZZLE) {
          row = a.ok() ? row + 1 : 0;
          // the first puzzles only find out how strong the player is: they may all be too easy
          int most = rated > RATED_PUZZLES ? row : Math.min(row, Feat.PUZZLE_ROW.need(0));
          best(Feat.PUZZLE_ROW, most, day);
          if (!Double.isNaN(from)) {
            best(Feat.PUZZLE_CLIMB, (int) ((rating.value() - from) / PUZZLE_RANK), day);
          }
        }
        if (t == Training.READ) {
          stairs.answer(a.level(), a.ok());
          best(Feat.READ, stairs.reached(), day);
        }
        if (!a.ok() || !fresh) continue;
        switch (t) {
          case PUZZLE -> of(Feat.PUZZLES).add(day);
          case READ -> of(Feat.READS).add(day);
          case JUDGE -> of(Feat.JUDGE).add(day);
          case GUESS -> of(Feat.GUESS).add(day);
          case GRILL -> of(Feat.GRILL).add(day);
          case BACK -> of(Feat.BACK).add(day);
          case GHOST -> of(Feat.GHOST).add(day);
          case RUSH -> {} // its best run counts
          case BOSS, FOX -> {} // no achievement of their own yet
        }
      }
    }

    void habits(TreeSet<LocalDate> active) {
      for (Streak.Run r : Streak.runs(active)) best(Feat.DAYS_ROW, r.days(), r.day());
      Map<YearMonth, Integer> months = new HashMap<>();
      for (LocalDate d : active) {
        of(Feat.DAYS).add(d);
        if (d.getDayOfYear() == 1) of(Feat.NEW_YEAR).add(d);
        if (months.merge(YearMonth.from(d), 1, Integer::sum) == FULL_MONTH) of(Feat.MONTHS).add(d);
        if (d.getDayOfWeek() == DayOfWeek.SUNDAY
            && active.subSet(d.minusDays(6), true, d, true).size() == 7) {
          of(Feat.WEEKS).add(d);
        }
        if (kinds.getOrDefault(d, Set.of()).size() >= KINDS) of(Feat.ALL_ROUND).add(d);
      }
      days.forEach((d, all) -> best(Feat.BIG_DAY, all.points() / 1000, d));
    }
  }
}
