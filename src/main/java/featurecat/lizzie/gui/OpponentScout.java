package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.progress.OpponentLog;
import featurecat.lizzie.progress.Opponents;
import featurecat.lizzie.rating.GameRater;
import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.RatingRun;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds out how strong the player's opponents are from their own games: fetches a few newest ones
 * of each from Fox and grades them, while the app is open and nothing else needs the engine. It
 * takes one game at a time, rests as long as each took, and lets the engine go at once when the
 * user wants the board analysed.
 *
 * <p>One thread runs {@link #run}; everything but the few fields under {@code this} is its own.
 */
final class OpponentScout implements Runnable {
  private static final Logger LOG = LoggerFactory.getLogger(OpponentScout.class);

  /** Opponents asked about before the engine starts for their games: starting it is work too. */
  static final int TOGETHER = 8;

  /** Pause between two players on Fox. */
  static final long POLITE_MILLIS = 2_000;

  /** Nothing else must have needed the engine for so long before it is started. */
  static final long QUIET_MILLIS = 60_000;

  static final long LONGEST_REST_MILLIS = 60_000;

  /** Pause before looking again when there was nothing to do, and when something went wrong. */
  static final long LATER_MILLIS = 10 * 60_000;

  static final long TROUBLE_MILLIS = 20 * 60_000;

  /** Until something is asked for. */
  static final long FOREVER = Long.MAX_VALUE;

  /** Players in a row whose games did not come before Fox is taken to be out of reach. */
  static final int NO_ANSWERS = 3;

  /** How often a window that is open hears of new grades. */
  static final long NEWS_MILLIS = 60_000;

  enum Doing {
    OFF,
    /** There is no Fox game of the player to find opponents in. */
    NO_GAMES,
    /** Something else needs the engine. */
    WAITING,
    FETCHING,
    GRADING,
    DONE,
    NO_FOX,
    FAILED
  }

  /**
   * How far it is.
   *
   * @param depth the place of the search depth in {@link PlayerStrengthChoices#DEPTHS}
   * @param known opponents who are done, of {@code all}
   * @param detail the player it is at, or what went wrong
   */
  record State(boolean on, int depth, int known, int all, Doing doing, String detail) {}

  /** Hears the scout, on its thread. */
  interface Listener {
    void state(State state);

    /** Grades came in that change the player's level. */
    void graded();
  }

  /** The library and its engine. */
  record Desk(
      ProgressFeed.Source source,
      ProgressFeed.Grading grading,
      Supplier<PlayerDirectory> people,
      Supplier<String> player) {}

  private final Desk desk;
  private final OpponentLog log;
  private final Supplier<LocalDate> today;
  private final LongSupplier clock;
  private final Listener listener;

  // its own
  private ProgressShelf shelf;
  private Opponents plan = new Opponents(List.of(), List.of(), List.of());
  private final Set<String> batch = new LinkedHashSet<>();
  // names Fox gave no answer about since it last gave one
  private final Set<String> silent = new LinkedHashSet<>();
  private int fetched;
  private long toldAt;

  // from any thread
  private boolean closed;
  private boolean poked;
  private boolean held;
  private long freeSince;
  private volatile RatingRun run;
  private volatile ProgressFeed.Fetch fetch;

  OpponentScout(
      Desk desk,
      OpponentLog log,
      Supplier<LocalDate> today,
      LongSupplier clock,
      Listener listener) {
    this.desk = desk;
    this.log = log;
    this.today = today;
    this.clock = clock;
    this.freeSince = clock.getAsLong();
    this.listener = listener;
  }

  // ---- asked from other threads

  /** Turns it on or off. */
  void on(boolean now) {
    log.on(now);
    if (!now) letGo();
    poke();
  }

  void depth(int depth) {
    log.visits(PlayerStrengthChoices.DEPTHS[depth]);
    letGo();
    poke();
  }

  boolean isOn() {
    return log.on();
  }

  /** Something else needs the engine, or does not any more. */
  void hold(boolean now) {
    synchronized (this) {
      if (held == now) return;
      held = now;
      if (!now) freeSince = clock.getAsLong();
    }
    if (now) letGo();
    poke();
  }

  /** There may be something new to do: games came in, or another player was picked. */
  synchronized void poke() {
    poked = true;
    notifyAll();
  }

  void close() {
    synchronized (this) {
      closed = true;
      notifyAll();
    }
    letGo();
  }

  private void letGo() {
    RatingRun r = run;
    if (r != null) r.stop();
    ProgressFeed.Fetch f = fetch;
    if (f != null) f.cancel();
  }

  private synchronized boolean isClosed() {
    return closed;
  }

  /** How long until the engine may be used; 0 for now. */
  private synchronized long taken() {
    if (held) return FOREVER;
    return Math.max(0, freeSince + QUIET_MILLIS - clock.getAsLong());
  }

  // ---- its thread

  @Override
  public void run() {
    while (!isClosed()) {
      long wait;
      try {
        wait = step();
      } catch (RuntimeException e) {
        LOG.warn("Looking into the opponents' games stopped", e);
        tell(Doing.FAILED, message(e));
        wait = TROUBLE_MILLIS;
      }
      sleep(wait);
    }
  }

  /** Waits, or until somebody pokes it. */
  private synchronized void sleep(long millis) {
    long until = millis == FOREVER ? FOREVER : clock.getAsLong() + millis;
    try {
      while (!closed && !poked) {
        long left = until == FOREVER ? 0 : until - clock.getAsLong();
        if (until != FOREVER && left <= 0) break;
        wait(left);
      }
    } catch (InterruptedException e) {
      closed = true;
    }
    poked = false;
  }

  /** Does one thing; returns how long to wait before the next. */
  long step() {
    if (!log.on()) {
      tell(Doing.OFF, "");
      return FOREVER;
    }
    if (batch.isEmpty() && fetched == 0) look();
    if (plan.all() == 0) {
      tell(Doing.NO_GAMES, "");
      return LATER_MILLIS;
    }
    long taken = taken();
    if (taken > 0) {
      tell(Doing.WAITING, "");
      return taken;
    }
    if (fetched < TOGETHER && !plan.ask().isEmpty()) return ask(plan.ask().get(0));
    fetched = 0;
    batch.addAll(plan.open().stream().limit(TOGETHER).toList());
    List<Integer> games = shelf.missing(List.copyOf(batch), Opponents.ENOUGH);
    batch.clear();
    if (!games.isEmpty()) return grade(games);
    if (!plan.ask().isEmpty()) return POLITE_MILLIS;
    tell(Doing.DONE, "");
    return LATER_MILLIS;
  }

  /** Reads the library: the player's games, and those of the people in them. */
  private void look() {
    if (shelf == null) {
      shelf = new ProgressShelf(desk.source(), desk.grading().store().get(), desk.people());
    }
    String me = desk.player().get();
    try {
      shelf.put(desk.source().games(Set.of()));
      List<Opponents.Meeting> meetings = new ArrayList<>();
      String id = shelf.id(me);
      for (OpeningDatabase.GameRef g : shelf.of(me)) {
        if (!ProgressShelf.fox(g) || meetings.size() == Opponents.MEETINGS) continue;
        boolean black = shelf.id(g.metadata().blackPlayer()).equals(id);
        String name = black ? g.metadata().whitePlayer() : g.metadata().blackPlayer();
        meetings.add(new Opponents.Meeting(shelf.id(name), name, ProgressShelf.day(g.metadata())));
      }
      for (Opponents.Meeting m : meetings) {
        for (OpeningDatabase.GameRef g : shelf.of(m.name())) shelf.look(g);
      }
      plan =
          Opponents.of(
              meetings,
              name -> graded(name),
              name -> shelf.missing(List.of(name), Opponents.ENOUGH).size(),
              log::asked);
      for (String name : silent) plan = plan.without(name);
    } catch (IOException e) {
      LOG.warn("Could not read the library", e);
      plan = new Opponents(List.of(), List.of(), List.of());
    }
  }

  private int graded(String name) {
    return (int) shelf.of(name).stream().filter(g -> shelf.rating(g.id()) != null).count();
  }

  /** Fetches somebody's newest games. */
  private long ask(String name) {
    tell(Doing.FETCHING, name);
    OpeningImporter.Report report = null;
    ProgressFeed.Fetch f =
        desk.source().fetch(List.of(name), Opponents.ENOUGH, null, (a, b, c, d) -> {});
    fetch = f;
    try {
      report = f.await();
    } catch (IOException e) {
      LOG.info("No games of an opponent: {}", message(e));
    } finally {
      fetch = null;
    }
    if (isClosed() || !log.on()) return 0;
    if (report != null && report.cancelled()) return 0;
    fetched++;
    boolean came =
        report != null && (report.failedGames() == 0 || report.gamesAdded() > 0 || report.nobody());
    silent.add(name);
    if (!came) {
      if (silent.size() < NO_ANSWERS) {
        plan = plan.without(name);
        return POLITE_MILLIS;
      }
      silent.clear();
      fetched = 0;
      tell(Doing.NO_FOX, "");
      return TROUBLE_MILLIS;
    }
    // those before this one are not there, or show their games to nobody
    log.ask(silent.stream().map(shelf::id).toList(), today.get());
    silent.clear();
    batch.add(name);
    int soFar = fetched;
    look();
    fetched = soFar;
    return POLITE_MILLIS;
  }

  private long grade(List<Integer> games) {
    int visits = log.visits();
    String[] error = new String[1];
    long[] startedAt = {-1};
    int[] graded = {0};
    tell(Doing.GRADING, "");
    RatingRun r =
        new RatingRun(
            games,
            desk.source(),
            desk.grading().store().get(),
            desk.grading().starter(),
            visits,
            desk.grading().network().get(),
            new RatingRun.Listener() {
              @Override
              public void rated(int id, GameRating rating, boolean analysed) {
                shelf.rated(id, rating);
                if (analysed) graded[0]++;
                news(false);
              }

              @Override
              public void unrated(int id, GameRater.Unrated why) {
                shelf.unrated(id, why);
              }

              @Override
              public void pending(int id) {}

              @Override
              public void finished(String why) {
                error[0] = why;
              }
            },
            true);
    r.gently(
        () -> {
          long now = clock.getAsLong();
          if (startedAt[0] >= 0) rest(Math.min(LONGEST_REST_MILLIS, now - startedAt[0]));
          startedAt[0] = clock.getAsLong();
          if (isClosed() || taken() > 0 || !log.on()) r.stop();
        });
    run = r;
    try {
      if (taken() > 0) r.stop();
      r.run(true);
    } finally {
      run = null;
    }
    if (graded[0] > 0) news(true);
    if (error[0] != null) {
      tell(Doing.FAILED, error[0]);
      return TROUBLE_MILLIS;
    }
    return 0;
  }

  /** Gives the computer back for a while; ends early when the engine has to go anyway. */
  private synchronized void rest(long millis) {
    long until = clock.getAsLong() + millis;
    try {
      while (!closed && !held && clock.getAsLong() < until) wait(until - clock.getAsLong());
    } catch (InterruptedException e) {
      closed = true;
    }
  }

  private void news(boolean last) {
    long now = clock.getAsLong();
    if (!last && now - toldAt < NEWS_MILLIS) return;
    toldAt = now;
    listener.graded();
  }

  private void tell(Doing doing, String detail) {
    listener.state(
        new State(
            log.on(),
            PlayerStrengthChoices.depthOf(log.visits()),
            plan.known().size(),
            plan.all(),
            doing,
            detail));
  }

  private static String message(Exception e) {
    return e.getMessage() == null ? e.toString() : e.getMessage();
  }
}
