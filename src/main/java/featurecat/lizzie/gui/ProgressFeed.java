package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.explorer.SgfGameIndexer;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.GameRater;
import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.KifuGame;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.RatingRun;
import featurecat.lizzie.rating.RatingStore;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Brings the progress window its figures: reads the library and the grades it has, fetches the
 * player's new Fox games, has them graded, newest first, and shows the figures again as they come
 * in. All of it, and everything it knows, belongs to one worker thread; the event thread only asks,
 * stops, and is told.
 */
final class ProgressFeed {
  private static final Logger LOG = LoggerFactory.getLogger(ProgressFeed.class);

  /** Games fetched for a player who has none yet, and the most fetched later. */
  static final int FIRST_GAMES = 100;

  static final int MORE_GAMES = 300;

  /** Games graded before their course was kept that one update grades again. */
  static final int OLD_GRADES = 100;

  /** Pause between two looks at a run's figures. */
  static final long REFRESH_MILLIS = 5000;

  /** Reading this long, the window shows the player's own figures before it has all others'. */
  static final long PATIENCE_MILLIS = 1500;

  /** Pause between two signs that the engine is getting on. */
  static final long SIGN_MILLIS = 150;

  /** The library the games come from; asked on the worker thread, so it may wait. */
  interface Source extends RatingRun.Records {
    Path folder();

    List<OpeningDatabase.GameRef> games() throws IOException;

    /**
     * Starts fetching the newest games of Fox accounts into the library.
     *
     * @param from the first day wanted, or null
     */
    Fetch fetch(
        List<String> accounts, int games, LocalDate from, OpeningImporter.Progress progress);
  }

  /** Games on their way. */
  interface Fetch {
    OpeningImporter.Report await() throws IOException;

    void cancel();
  }

  /** A name in the library, graded or not. */
  record Name(String id, String name, int games) {}

  enum Work {
    READING,
    FETCHING,
    GRADING,
    IDLE
  }

  /** How the last piece of work ended. */
  enum End {
    NONE,
    UP_TO_DATE,
    NEW_GAMES,
    NO_FOX,
    NOBODY,
    STOPPED,
    FAILED
  }

  /**
   * What is going on.
   *
   * @param done of {@code total}, while something is counted
   * @param end how it ended, once idle; {@code detail} says the number of new games, the name
   *     nobody has, or the error, and while grading the minutes left ("" when not known yet)
   */
  record Status(Work work, int done, int total, End end, String detail) {
    static final Status READING = new Status(Work.READING, 0, 0, End.NONE, "");

    static Status idle(End end, String detail) {
      return new Status(Work.IDLE, 0, 0, end, detail);
    }

    boolean busy() {
      return work != Work.IDLE;
    }
  }

  /** Hears the feed, on the event thread. */
  interface View {
    /** Everybody in the library, most games first. */
    void names(List<Name> names);

    /**
     * The player's figures.
     *
     * @param player the name they were picked by
     */
    void progress(String player, Progress progress);

    /**
     * The player has no graded game yet.
     *
     * @param waiting their games that can be graded
     */
    void nothingGraded(String player, int waiting);

    /** Nobody is picked, or the one who was has no game here. */
    void nobody();

    void status(Status status);

    /**
     * Games are being graded.
     *
     * @param games the positions searched so far, counted in games
     */
    void searched(double games);
  }

  /** What makes the feed's grading go: visits for each move, the engine and its network. */
  record Grading(int visits, RatingRun.EngineStarter starter, Supplier<String> network) {}

  private final Source source;
  private final RatingStore store;
  private final Supplier<PlayerDirectory> people;
  private final Supplier<Grading> grading;
  private final Supplier<LocalDate> today;
  private final LongSupplier clock;
  private final Executor worker;
  private final Consumer<Runnable> post;
  private final View view;

  // the worker's own
  private List<OpeningDatabase.GameRef> games = List.of();
  private final Map<Integer, GameRating> ratings = new HashMap<>();
  private final Map<Integer, String> digests = new HashMap<>();
  private final Set<Integer> ungradable = new HashSet<>();
  private PlayerDirectory directory = PlayerDirectory.of(List.of(), List.of());
  private final Map<String, String> ids = new HashMap<>();
  private String player = "";
  private long shownAt;

  // asked from the event thread while the worker is busy
  private volatile boolean stopped;
  private volatile boolean closed;
  private volatile Fetch fetch;
  private volatile RatingRun run;

  ProgressFeed(
      Source source,
      Supplier<PlayerDirectory> people,
      Supplier<Grading> grading,
      Supplier<LocalDate> today,
      LongSupplier clock,
      Executor worker,
      Consumer<Runnable> post,
      View view) {
    this.source = source;
    this.store = RatingStore.open(source.folder().resolve(PlayerStrengthWindow.FOLDER));
    this.people = people;
    this.grading = grading;
    this.today = today;
    this.clock = clock;
    this.worker = worker;
    this.post = post;
    this.view = view;
  }

  // ---- asked on the event thread

  /** Reads the library and shows the figures of {@code name}, or everybody when it is "". */
  void open(String name) {
    ask(
        () -> {
          player = name;
          read();
          show();
          idle(End.NONE, "");
        });
  }

  /** Shows another player. */
  void pick(String name) {
    stop();
    ask(
        () -> {
          player = name;
          show();
          idle(End.NONE, "");
        });
  }

  /** Fetches what is new, then grades what is not graded. */
  void update() {
    ask(
        () -> {
          int before = mine().size();
          boolean reached = true;
          List<String> accounts = accounts();
          if (!accounts.isEmpty()) {
            reached = fetch(accounts, MORE_GAMES, lastFoxDay());
            if (stopped) {
              ended();
              return;
            }
            read();
            if (mine().size() > before) show();
          }
          if (!grade()) return;
          int more = mine().size() - before;
          if (more > 0) idle(End.NEW_GAMES, Integer.toString(more));
          else if (reached) idle(End.UP_TO_DATE, "");
          else idle(End.NO_FOX, "");
        });
  }

  /** Fetches the games of a Fox player who is not in the library, and makes them the player. */
  void fetchPlayer(String account) {
    ask(
        () -> {
          boolean reached = fetch(List.of(account), FIRST_GAMES, null);
          read();
          String id = id(account);
          boolean here = games.stream().anyMatch(g -> plays(g, id));
          if (!here) {
            if (stopped) ended();
            else idle(reached ? End.NOBODY : End.NO_FOX, account);
            return;
          }
          player = account;
          show();
          if (stopped) ended();
          else if (grade()) idle(End.NEW_GAMES, Integer.toString(mine().size()));
        });
  }

  /** Ends what is going on; what was fetched and graded so far stays. */
  void stop() {
    stopped = true;
    Fetch f = fetch;
    if (f != null) f.cancel();
    RatingRun r = run;
    if (r != null) r.stop();
  }

  /** The window is gone. */
  void close() {
    closed = true;
    stop();
  }

  private void ask(Runnable work) {
    worker.execute(
        () -> {
          if (closed) return;
          stopped = false;
          try {
            work.run();
          } catch (RuntimeException e) {
            LOG.warn("The progress window's work stopped", e);
            idle(End.FAILED, message(e));
          }
        });
  }

  // ---- the worker's

  private static String message(Exception e) {
    return e.getMessage() == null ? e.toString() : e.getMessage();
  }

  private void tell(Runnable what) {
    if (!closed) post.accept(what);
  }

  private void status(Status s) {
    tell(() -> view.status(s));
  }

  private void idle(End end, String detail) {
    status(Status.idle(end, detail));
  }

  private void ended() {
    idle(End.STOPPED, "");
  }

  /**
   * Reads the list of games, and the grades of those not looked at before: the player's own first,
   * so that a very large library does not keep them waiting for everybody else's.
   */
  private void read() {
    status(Status.READING);
    long startedAt = clock.getAsLong();
    boolean early = false;
    directory = people.get();
    ids.clear();
    try {
      games = source.games();
      int done = 0;
      Set<OpeningDatabase.GameRef> order = new LinkedHashSet<>(mine());
      int own = order.size();
      order.addAll(games);
      int at = 0;
      for (OpeningDatabase.GameRef g : order) {
        if (closed) return;
        if (at++ >= own && own > 0 && !early && clock.getAsLong() - startedAt > PATIENCE_MILLIS) {
          early = true;
          show();
        }
        if (!g.hasRecord() || digests.containsKey(g.id())) continue;
        String record = source.load(g.id());
        if (record == null) continue;
        String digest = RatingStore.digest(record);
        digests.put(g.id(), digest);
        GameRating r = store.get(digest);
        if (r != null) ratings.put(g.id(), r);
        if (++done % 400 == 0) status(new Status(Work.READING, done, games.size(), End.NONE, ""));
      }
    } catch (IOException e) {
      LOG.warn("Could not read the library", e);
    }
    List<Name> names = names();
    tell(() -> view.names(names));
  }

  private List<Name> names() {
    Map<String, Map<String, Integer>> spellings = new HashMap<>();
    for (OpeningDatabase.GameRef g : games) {
      for (String name : List.of(g.metadata().blackPlayer(), g.metadata().whitePlayer())) {
        String id = id(name);
        if (!id.isEmpty()) {
          spellings.computeIfAbsent(id, k -> new HashMap<>()).merge(name.trim(), 1, Integer::sum);
        }
      }
    }
    List<Name> names = new ArrayList<>();
    spellings.forEach(
        (id, all) -> {
          String preferred = directory.preferredName(id);
          String most =
              all.entrySet().stream()
                  .max(
                      Map.Entry.<String, Integer>comparingByValue()
                          .thenComparing(Map.Entry.comparingByKey()))
                  .orElseThrow()
                  .getKey();
          int count = all.values().stream().mapToInt(Integer::intValue).sum();
          names.add(new Name(id, preferred.isEmpty() ? most : preferred, count));
        });
    names.sort(Comparator.comparingInt((Name n) -> -n.games()).thenComparing(Name::name));
    return List.copyOf(names);
  }

  /** Who a name stands for; asked again and again, so remembered. */
  private String id(String name) {
    return ids.computeIfAbsent(name, directory::id);
  }

  private boolean plays(OpeningDatabase.GameRef g, String id) {
    return !id.isEmpty()
        && (id(g.metadata().blackPlayer()).equals(id) || id(g.metadata().whitePlayer()).equals(id));
  }

  /** The player's games, newest first. */
  private List<OpeningDatabase.GameRef> mine() {
    String id = id(player);
    return games.stream().filter(g -> plays(g, id)).toList();
  }

  /** The Fox names the player's own games were fetched for. */
  private List<String> accounts() {
    String id = id(player);
    Set<String> accounts = new LinkedHashSet<>();
    for (OpeningDatabase.GameRef g : mine()) {
      String from = g.metadata().source();
      if (!from.startsWith("fox:")) continue;
      for (String name : List.of(g.metadata().blackPlayer(), g.metadata().whitePlayer())) {
        if (id(name).equals(id)) accounts.add(name.trim());
      }
    }
    return List.copyOf(accounts);
  }

  /** The day before the newest Fox game: the day itself may have brought more since. */
  private LocalDate lastFoxDay() {
    LocalDate last = null;
    for (OpeningDatabase.GameRef g : mine()) {
      GameMetadata m = g.metadata();
      if (!m.source().startsWith("fox:") || m.date().length() < 10) continue;
      try {
        LocalDate day = LocalDate.parse(m.date().substring(0, 10));
        if (last == null || day.isAfter(last)) last = day;
      } catch (DateTimeParseException e) {
        // a date written in another way
      }
    }
    return last == null ? null : last.minusDays(1);
  }

  /** Fetches games; false when Fox could not be reached. */
  private boolean fetch(List<String> accounts, int most, LocalDate from) {
    status(new Status(Work.FETCHING, 0, 0, End.NONE, ""));
    Fetch f =
        source.fetch(
            accounts,
            most,
            from,
            (done, total, added, account) ->
                view.status(new Status(Work.FETCHING, added, 0, End.NONE, "")));
    fetch = f;
    try {
      if (stopped) f.cancel();
      OpeningImporter.Report report = f.await();
      return report.failedGames() == 0 || report.gamesAdded() > 0;
    } catch (IOException e) {
      LOG.info("Fetching games failed: {}", message(e));
      return false;
    } finally {
      fetch = null;
    }
  }

  /** The player's games the engine still has to look at, newest first. */
  private List<Integer> waiting(int visits) {
    List<Integer> fresh = new ArrayList<>();
    List<Integer> old = new ArrayList<>();
    for (OpeningDatabase.GameRef g : mine()) {
      if (!g.hasRecord() || ungradable.contains(g.id())) continue;
      GameRating r = ratings.get(g.id());
      if (r == null) {
        if (gradable(g.id())) fresh.add(g.id());
      } else if (r.story() == null && r.visits() <= visits && old.size() < OLD_GRADES) {
        old.add(g.id());
      }
    }
    fresh.addAll(old);
    return fresh;
  }

  private boolean gradable(int id) {
    try {
      String record = source.load(id);
      if (record != null && GameRater.unrated(KifuGame.parse(record)) == null) return true;
    } catch (IOException | IllegalArgumentException e) {
      LOG.debug("Game {} cannot be graded", id, e);
    }
    ungradable.add(id);
    return false;
  }

  /** Grades what waits; false when it did not get through (and the view was told). */
  private boolean grade() {
    Grading with = grading.get();
    List<Integer> ids = waiting(with.visits());
    if (ids.isEmpty()) return true;
    status(new Status(Work.GRADING, 0, ids.size(), End.NONE, ""));
    String[] error = new String[1];
    int[] done = new int[1];
    RatingRun r =
        new RatingRun(
            ids,
            source,
            store,
            with.starter(),
            with.visits(),
            with.network().get(),
            new RatingRun.Listener() {
              @Override
              public void rated(int gameId, GameRating rating, boolean analysed) {
                if (!analysed) return;
                ratings.put(gameId, rating);
                counted();
                if (done[0] == 1 || clock.getAsLong() - shownAt >= REFRESH_MILLIS) show();
              }

              @Override
              public void unrated(int gameId, GameRater.Unrated why) {
                ungradable.add(gameId);
                counted();
              }

              private volatile double searched;
              private volatile long startedAt = -1;
              private long toldAt;

              @Override
              public void searched(double games) {
                long now = clock.getAsLong();
                if (startedAt < 0) startedAt = now;
                searched = games;
                if (now - toldAt < SIGN_MILLIS) return;
                toldAt = now;
                tell(() -> view.searched(games));
              }

              @Override
              public void pending(int gameId) {}

              @Override
              public void finished(String why) {
                error[0] = why;
              }

              private void counted() {
                done[0]++;
                String left = minutesLeft(clock.getAsLong() - startedAt, searched, ids.size());
                status(new Status(Work.GRADING, done[0], ids.size(), End.NONE, left));
              }
            },
            true);
    run = r;
    try {
      if (stopped) r.stop();
      r.run(true);
    } finally {
      run = null;
    }
    if (closed) return false;
    show();
    if (error[0] != null) {
      idle(End.FAILED, error[0]);
      return false;
    }
    if (stopped) {
      ended();
      return false;
    }
    return true;
  }

  /** The minutes the rest will take, in steps that do not flicker; "" when it cannot be said. */
  static String minutesLeft(long millis, double searched, int games) {
    if (searched < 0.9 || millis < 5000) return "";
    double minutes = millis / searched * Math.max(0, games - searched) / 60000;
    long step = minutes > 60 ? 10 : minutes > 15 ? 5 : 1;
    return Long.toString(Math.max(1, Math.round(minutes / step) * step));
  }

  /** Works the figures out again and shows them. */
  private void show() {
    if (closed) return;
    String id = id(player);
    if (id.isEmpty() || mine().isEmpty()) {
      tell(view::nobody);
      return;
    }
    Path kept = source.folder().resolve(Progress.FOLDER);
    Progress p = library().of(id, today.get(), kept, run == null);
    shownAt = clock.getAsLong();
    String name = player;
    if (p != null) {
      tell(() -> view.progress(name, p));
      return;
    }
    int waiting = waiting(Integer.MAX_VALUE).size();
    tell(() -> view.nothingGraded(name, waiting));
  }

  private Progress.Library library() {
    List<PlayerRatings.Game> graded = new ArrayList<>();
    for (OpeningDatabase.GameRef ref : games) {
      GameRating r = ratings.get(ref.id());
      if (r != null) graded.add(graded(ref, r));
    }
    return new Progress.Library(graded, directory);
  }

  /** A library game with its grade. */
  static PlayerRatings.Game graded(OpeningDatabase.GameRef ref, GameRating r) {
    GameMetadata m = ref.metadata();
    boolean partial =
        m.source().startsWith("fox:") && r.totalMoves() == SgfGameIndexer.PREFIX_MOVES;
    return new PlayerRatings.Game(
        ref.id(),
        m.date(),
        m.blackPlayer(),
        m.whitePlayer(),
        m.blackRank(),
        m.whiteRank(),
        m.result(),
        partial,
        r);
  }
}
