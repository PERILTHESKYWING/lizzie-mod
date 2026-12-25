package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.explorer.SgfGameIndexer;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Rivals;
import featurecat.lizzie.progress.Training;
import featurecat.lizzie.rating.GameRater;
import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.GradingOrder;
import featurecat.lizzie.rating.KifuGame;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerNames;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.RatingRun;
import featurecat.lizzie.rating.RatingStore;
import featurecat.lizzie.rating.SkillTrack;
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
 * Brings the progress window its figures: reads the library and the grades it has, takes in kifus,
 * fetches new Fox games of the player and of those they want to race, has games graded, and shows
 * the figures again as they come in. All of it, and everything it knows, belongs to one worker
 * thread; the event thread only asks, stops, and is told.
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

  /** Games fetched of somebody the player wants on the wall, and how many of them are graded. */
  static final int RIVAL_GAMES = 5;

  /**
   * Somebody in a folder of kifus is hung from so many games there; in a small folder everybody.
   */
  static final int FOLDER_GAMES = 2;

  static final int SMALL_FOLDER = 60;

  /** The most players one folder hangs on the wall. */
  static final int FOLDER_PLAYERS = 200;

  /** The library the games come from; asked on the worker thread, so it may wait. */
  interface Source extends RatingRun.Records {
    Path folder();

    List<OpeningDatabase.Collection> collections() throws IOException;

    /**
     * @param collections the collections to take, none for all of them
     */
    List<OpeningDatabase.GameRef> games(Set<Integer> collections) throws IOException;

    /** Starts taking SGF files, ZIP archives and whole folders into a collection. */
    Fetch add(List<Path> files, String collection, OpeningImporter.Progress progress);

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
    ADDING,
    GRADING,
    IDLE
  }

  /** How the last piece of work ended. */
  enum End {
    NONE,
    UP_TO_DATE,
    NEW_GAMES,
    /** Kifus came in: {@code done} new games, {@code total} that were there already. */
    ADDED,
    GRADED,
    /** Players were hung on the wall: {@code done} of them. */
    HUNG,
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

    /** Everybody in the library with their level. */
    void people(ProgressPeople people);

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

  /** What makes the feed's grading go: the engine and its network. */
  record Grading(RatingRun.EngineStarter starter, Supplier<String> network) {}

  private final Source source;
  private final RatingStore store;
  private final Supplier<PlayerDirectory> people;
  private final Supplier<Training.Log> training;
  private final Grading grading;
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
  private final Set<Integer> inTicked = new HashSet<>();
  private String error = "";
  private PlayerStrengthChoices choices;
  private List<OpeningDatabase.Collection> kifus = List.of();
  private Set<Integer> ticked = Set.of();
  private String player = "";
  private PlayerRatings.Table table;
  private Map<String, SkillTrack> tracks = Map.of();
  private long shownAt;
  private long showTook;

  // asked from the event thread while the worker is busy
  private volatile boolean stopped;
  private volatile boolean closed;
  private volatile Fetch fetch;
  private volatile RatingRun run;

  ProgressFeed(
      Source source,
      Supplier<PlayerDirectory> people,
      Supplier<Training.Log> training,
      Grading grading,
      Supplier<LocalDate> today,
      LongSupplier clock,
      Executor worker,
      Consumer<Runnable> post,
      View view) {
    this.source = source;
    this.store = RatingStore.open(source.folder().resolve(RatingEngine.FOLDER));
    this.choices = PlayerStrengthChoices.load(source.folder());
    this.people = people;
    this.training = training;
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
          if (!grade(waiting(visits()), visits())) return;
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
          else if (grade(waiting(visits()), visits())) {
            idle(End.NEW_GAMES, Integer.toString(mine().size()));
          }
        });
  }

  /** Takes only some collections for the list of players, or all of them again. */
  void tick(Set<Integer> collections) {
    ask(
        () -> {
          choose(choices.withCollections(collections));
          readTicked();
          people(library());
          idle(End.NONE, "");
        });
  }

  void depth(int depth) {
    ask(
        () -> {
          choose(choices.withDepth(depth));
          people();
        });
  }

  void sort(ProgressPeople.Sort by) {
    ask(
        () -> {
          choose(choices.withSort(by.ordinal()));
          people();
        });
  }

  /**
   * Takes kifus into a collection of the library.
   *
   * @param hang whether the players found in them go on the wall
   */
  void add(List<Path> files, String collection, boolean hang) {
    ask(
        () -> {
          status(new Status(Work.ADDING, 0, 0, End.NONE, ""));
          OpeningImporter.Report report =
              load(
                  source.add(
                      files,
                      collection,
                      (done, total, added, name) ->
                          view.status(new Status(Work.ADDING, added, 0, End.NONE, ""))));
          if (report == null) {
            idle(End.FAILED, error);
            return;
          }
          if (!choices.collections().isEmpty()) tickToo(collection);
          read();
          if (hang) {
            List<String> names = inside(collection);
            rivals().add(names);
            show();
            if (stopped) ended();
            else if (gradeSome(names)) hung(names.size());
            return;
          }
          show();
          if (stopped) ended();
          else status(added(report));
        });
  }

  private static Status added(OpeningImporter.Report report) {
    return new Status(
        Work.IDLE,
        report.gamesAdded(),
        report.duplicates(),
        End.ADDED,
        Integer.toString(report.failedGames()));
  }

  /** Hangs players on the wall: those the library does not know are looked for on Fox. */
  void hang(List<String> names) {
    ask(
        () -> {
          List<String> unknown = names.stream().filter(n -> count(n) < RIVAL_GAMES).toList();
          boolean reached = unknown.isEmpty() || fetch(unknown, RIVAL_GAMES, null);
          read();
          List<String> here = names.stream().filter(n -> count(n) > 0).toList();
          rivals().add(here);
          show();
          if (stopped) {
            ended();
            return;
          }
          if (!gradeSome(here)) return;
          List<String> gone = names.stream().filter(n -> count(n) == 0).toList();
          if (gone.isEmpty()) hung(here.size());
          else idle(reached ? End.NOBODY : End.NO_FOX, String.join(", ", gone));
        });
  }

  private void hung(int count) {
    status(new Status(Work.IDLE, count, 0, End.HUNG, ""));
  }

  /** Takes a player's plate down again; one that hangs there by itself stays. */
  void takeDown(String id) {
    ask(
        () -> {
          Rivals rivals = rivals();
          rivals.remove(rivals.names().stream().filter(n -> id(n).equals(id)).toList());
          show();
        });
  }

  /** Grades what is left in the ticked collections, one game of each player in turn. */
  void gradeAll() {
    ask(
        () -> {
          List<Integer> ids = new ArrayList<>();
          for (OpeningDatabase.GameRef g : counted()) if (waits(g, visits())) ids.add(g.id());
          Map<Integer, List<String>> players = new HashMap<>();
          for (OpeningDatabase.GameRef g : games) {
            players.put(
                g.id(),
                List.of(id(g.metadata().blackPlayer()), id(g.metadata().whitePlayer())).stream()
                    .filter(i -> !i.isEmpty())
                    .toList());
          }
          if (grade(GradingOrder.byPlayer(ids, players::get), visits())) idle(End.GRADED, "");
        });
  }

  /** Grades the games of one player, newest first. */
  void gradePlayer(String id) {
    ask(
        () -> {
          List<Integer> ids = new ArrayList<>();
          for (OpeningDatabase.GameRef g : counted()) {
            if (plays(g, id) && waits(g, visits())) ids.add(g.id());
          }
          if (grade(ids, visits())) idle(End.GRADED, "");
        });
  }

  /** Makes two names one person. */
  void join(String name, String other) {
    renamed(() -> PlayerNames.join(source.folder(), List.of(name, other)));
  }

  /** Replaces the user's list of who is who. */
  void names(String list) {
    renamed(() -> PlayerNames.write(source.folder(), list));
  }

  private interface Naming {
    void write() throws IOException;
  }

  private void renamed(Naming naming) {
    ask(
        () -> {
          try {
            naming.write();
          } catch (IOException e) {
            LOG.warn("Could not save the names", e);
            idle(End.FAILED, message(e));
            return;
          }
          directory = people.get();
          ids.clear();
          List<Name> names = names();
          tell(() -> view.names(names));
          show();
          idle(End.NONE, "");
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

  private int visits() {
    return PlayerStrengthChoices.DEPTHS[choices.depth()];
  }

  private void choose(PlayerStrengthChoices now) {
    choices = now;
    choices.save(source.folder());
  }

  private Rivals rivals() {
    return Rivals.open(source.folder().resolve(Progress.FOLDER));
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
      games = source.games(Set.of());
      kifus = source.collections();
      int done = 0;
      Set<OpeningDatabase.GameRef> order = new LinkedHashSet<>(mine());
      int own = order.size();
      order.addAll(games);
      int at = 0;
      for (OpeningDatabase.GameRef g : order) {
        if (closed) return;
        if (at++ >= own && own > 0 && !early && clock.getAsLong() - startedAt > PATIENCE_MILLIS) {
          early = true;
          show(true);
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
    readTicked();
    List<Name> names = names();
    tell(() -> view.names(names));
  }

  /** Finds the games of the ticked collections, those of them that are still there. */
  private void readTicked() {
    Set<Integer> there = new HashSet<>(choices.collections());
    there.retainAll(kifus.stream().map(OpeningDatabase.Collection::id).toList());
    ticked = Set.of();
    inTicked.clear();
    if (there.isEmpty()) return;
    try {
      for (OpeningDatabase.GameRef g : source.games(there)) inTicked.add(g.id());
      ticked = Set.copyOf(there);
    } catch (IOException e) {
      LOG.warn("Could not read the chosen collections", e);
    }
  }

  /** Counts a new collection in when only some are ticked, or its games would not show. */
  private void tickToo(String collection) {
    try {
      Set<Integer> more = new HashSet<>(choices.collections());
      for (OpeningDatabase.Collection c : source.collections()) {
        if (c.name().equalsIgnoreCase(collection)) more.add(c.id());
      }
      choose(choices.withCollections(more));
    } catch (IOException e) {
      LOG.warn("Could not read the collections", e);
    }
  }

  /** The games the list of players is made from. */
  private List<OpeningDatabase.GameRef> counted() {
    if (ticked.isEmpty()) return games;
    return games.stream().filter(g -> inTicked.contains(g.id())).toList();
  }

  /** Those who play in a collection often enough, most games first, the player left out. */
  private List<String> inside(String collection) {
    Set<Integer> of = new HashSet<>();
    for (OpeningDatabase.Collection c : kifus) {
      if (c.name().equalsIgnoreCase(collection)) of.add(c.id());
    }
    if (of.isEmpty()) return List.of();
    List<Name> all;
    try {
      all = names(source.games(of));
    } catch (IOException e) {
      LOG.warn("Could not read the new collection", e);
      return List.of();
    }
    String me = id(player);
    int least = all.size() <= SMALL_FOLDER ? 1 : FOLDER_GAMES;
    return all.stream()
        .filter(n -> n.games() >= least && !n.id().equals(me))
        .limit(FOLDER_PLAYERS)
        .map(Name::name)
        .toList();
  }

  /** How many games somebody has here. */
  private long count(String name) {
    String id = id(name);
    return games.stream().filter(g -> plays(g, id)).count();
  }

  private List<Name> names() {
    return names(games);
  }

  private List<Name> names(List<OpeningDatabase.GameRef> of) {
    Map<String, Map<String, Integer>> spellings = new HashMap<>();
    for (OpeningDatabase.GameRef g : of) {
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
    OpeningImporter.Report report = load(f);
    return report != null && (report.failedGames() == 0 || report.gamesAdded() > 0);
  }

  /** Waits for games on their way; null when they did not come, and why is in {@link #error}. */
  private OpeningImporter.Report load(Fetch f) {
    fetch = f;
    try {
      if (stopped) f.cancel();
      return f.await();
    } catch (IOException e) {
      LOG.info("Fetching games failed: {}", message(e));
      error = message(e);
      return null;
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

  /** Whether a run at so many visits would look at a game. */
  private boolean waits(OpeningDatabase.GameRef g, int visits) {
    if (!g.hasRecord() || ungradable.contains(g.id())) return false;
    GameRating r = ratings.get(g.id());
    return r == null || r.visits() < visits;
  }

  /** Grades the newest games of people who have hardly any grade, not deeply: they are many. */
  private boolean gradeSome(List<String> names) {
    List<Integer> ids = new ArrayList<>();
    for (String name : names) {
      String id = id(name);
      int left = RIVAL_GAMES;
      for (OpeningDatabase.GameRef g : games) {
        if (left == 0) break;
        if (!plays(g, id)) continue;
        if (ratings.containsKey(g.id())) left--;
        else if (waits(g, 1) && gradable(g.id())) {
          left--;
          if (!ids.contains(g.id())) ids.add(g.id());
        }
      }
    }
    return grade(ids, Math.min(visits(), PlayerStrengthChoices.DEPTHS[0]));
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

  /** Grades games; false when it did not get through (and the view was told). */
  private boolean grade(List<Integer> ids, int visits) {
    if (ids.isEmpty()) return true;
    status(new Status(Work.GRADING, 0, ids.size(), End.NONE, ""));
    String[] error = new String[1];
    int[] done = new int[1];
    RatingRun r =
        new RatingRun(
            ids,
            source,
            store,
            grading.starter(),
            visits,
            grading.network().get(),
            new RatingRun.Listener() {
              @Override
              public void rated(int gameId, GameRating rating, boolean analysed) {
                if (!analysed) return;
                ratings.put(gameId, rating);
                counted();
                // in a large library working it all out takes a while: it stays a small part
                long pause = Math.max(REFRESH_MILLIS, 10 * showTook);
                if (done[0] == 1 || clock.getAsLong() - shownAt >= pause) show();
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
    show(false);
  }

  /**
   * @param early only the player's own games are read so far
   */
  private void show(boolean early) {
    if (closed) return;
    long startedAt = clock.getAsLong();
    Progress.Library all = library();
    if (!early) people(all);
    String id = id(player);
    if (id.isEmpty() || mine().isEmpty()) {
      if (!early) tell(view::nobody);
      return;
    }
    Path kept = source.folder().resolve(Progress.FOLDER);
    Progress p = all.of(id, today.get(), kept, training.get(), run == null && !early);
    shownAt = clock.getAsLong();
    showTook = shownAt - startedAt;
    String name = player;
    if (p != null) {
      tell(() -> view.progress(name, p));
      return;
    }
    if (early) return;
    int waiting = waiting(Integer.MAX_VALUE).size();
    tell(() -> view.nothingGraded(name, waiting));
  }

  /** Works out everybody's figures and shows them. */
  private void people(Progress.Library all) {
    Progress.Library of = ticked.isEmpty() ? all : library(inTicked::contains);
    table = of.table();
    tracks = of.tracks();
    people();
  }

  /** Shows them in another order, or with other games left to grade: their figures stay. */
  private void people() {
    if (table == null) return; // the library is still being read, and they come with it
    Map<String, PlayerRatings.Player> rated = new HashMap<>();
    for (PlayerRatings.Player p : table.players()) rated.put(p.id(), p);
    List<OpeningDatabase.GameRef> counted = counted();
    Map<String, Integer> left = new HashMap<>();
    int graded = 0;
    int waiting = 0;
    int noRecord = 0;
    for (OpeningDatabase.GameRef g : counted) {
      if (ratings.containsKey(g.id())) graded++;
      if (!g.hasRecord()) noRecord++;
      if (!waits(g, visits())) continue;
      waiting++;
      left.merge(id(g.metadata().blackPlayer()), 1, Integer::sum);
      left.merge(id(g.metadata().whitePlayer()), 1, Integer::sum);
    }
    List<ProgressPeople.Person> people = new ArrayList<>();
    for (Name n : names(counted)) {
      people.add(
          new ProgressPeople.Person(
              n.id(), n.name(), n.games(), left.getOrDefault(n.id(), 0), rated.get(n.id())));
    }
    Set<String> hung = new HashSet<>();
    for (String name : rivals().names()) hung.add(id(name));
    ProgressPeople told =
        new ProgressPeople(
            List.copyOf(people),
            List.copyOf(kifus),
            ticked,
            choices.depth(),
            choices.sort(),
            counted.size(),
            graded,
            waiting,
            noRecord,
            table.samePlayerGames().size(),
            id(player),
            hung,
            tracks);
    tell(() -> view.people(told));
  }

  private Progress.Library library() {
    return library(id -> true);
  }

  private Progress.Library library(java.util.function.IntPredicate counts) {
    List<PlayerRatings.Game> graded = new ArrayList<>();
    for (OpeningDatabase.GameRef ref : games) {
      GameRating r = ratings.get(ref.id());
      if (r != null && counts.test(ref.id())) graded.add(graded(ref, r));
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
