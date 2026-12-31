package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.KifuFiles;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.house.House;
import featurecat.lizzie.house.HouseRegister;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.PlayDays;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Rivals;
import featurecat.lizzie.progress.Training;
import featurecat.lizzie.progress.WatchedFolders;
import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.GradingOrder;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerNames;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.RatingRun;
import featurecat.lizzie.rating.RatingStore;
import featurecat.lizzie.rating.SkillTrack;
import featurecat.lizzie.rating.Unrated;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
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

    /** Another number whenever the games have changed, whoever changed them. */
    default int changes() {
      return 0;
    }

    List<OpeningDatabase.Collection> collections() throws IOException;

    /**
     * @param collections the collections to take, none for all of them
     */
    List<OpeningDatabase.GameRef> games(Set<Integer> collections) throws IOException;

    /** Starts taking SGF files, ZIP archives and whole folders into a collection. */
    Fetch add(List<Path> files, String collection, OpeningImporter.Progress progress);

    /**
     * Starts taking a game in that lies in no file.
     *
     * @param label what it is said to come from
     */
    Fetch take(String record, String label, String collection);

    /** Corrects what is known of a game; its record stays as it came. */
    void describe(int id, GameMetadata metadata) throws IOException;

    /** Takes games out of the library. */
    void remove(Set<Integer> ids) throws IOException;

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

    /** The player's games one by one, where they come from and what came in last. */
    void games(ProgressGames games);

    void status(Status status);

    /**
     * Games are being graded.
     *
     * @param games the positions searched so far, counted in games
     */
    void searched(double games);
  }

  /** What makes the feed's grading go: the engine, its network, and where the grades are kept. */
  record Grading(
      RatingRun.EngineStarter starter, Supplier<String> network, Supplier<RatingStore> store) {}

  private final Source source;
  private final Supplier<PlayerDirectory> people;
  private final Supplier<Training.Log> training;
  private final Grading grading;
  private final Supplier<LocalDate> today;
  private final LongSupplier clock;
  private final Executor worker;
  private final Consumer<Runnable> post;
  private final View view;

  // the worker's own
  private ProgressShelf shelf;
  private final Set<Integer> inTicked = new HashSet<>();
  private String error = "";
  private PlayerStrengthChoices choices;
  private List<OpeningDatabase.Collection> kifus = List.of();
  private Set<Integer> ticked = Set.of();
  private String player = "";
  private Progress shown;

  /** The state the library was in when it was read last. */
  private int changesRead;

  /** Answers in training that were counted in {@link #shown}. */
  private int trainedShown;

  private GamesOnShelf.Came came;

  /** The name the player said was theirs in what came in last, or null: undoing takes it back. */
  private String joined;

  /** Games as they came, before the player said which side was theirs. */
  private final Map<Integer, GameMetadata> asCame = new HashMap<>();

  private PlayerRatings.Table table;
  private Map<String, SkillTrack> tracks = Map.of();
  private Houses houses = Houses.EMPTY;
  private long shownAt;
  private long showTook;

  /** A grading made room for something else and goes on after it: its games are half done. */
  private boolean paused;

  // asked from the event thread while the worker is busy

  /** What cannot wait for the engine: grading makes room for it and goes on afterwards. */
  private final Queue<Runnable> urgent = new ConcurrentLinkedQueue<>();

  private volatile boolean stopped;
  private volatile boolean closed;

  /** How often the player pressed Stop; what was to happen by itself after it does not. */
  private final AtomicInteger stops = new AtomicInteger();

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
    halt();
    ask(
        () -> {
          become(name);
          show();
          idle(End.NONE, "");
        });
  }

  /** The window is somebody else's now: what came for the one before is no news to them. */
  private void become(String name) {
    if (!player.isEmpty() && !player.equals(name)) came(null);
    player = name;
  }

  /** Fetches what is new, then grades what is not graded. */
  void update() {
    ask(
        () -> {
          int before = mine().size();
          boolean reached = gather();
          if (stopped) {
            ended();
            return;
          }
          if (mine().size() > before) show();
          if (!grade(shelf.waiting(player, visits()), visits())) return;
          int more = mine().size() - before;
          if (more > 0) idle(End.NEW_GAMES, Integer.toString(more));
          else if (reached) idle(End.UP_TO_DATE, "");
          else idle(End.NO_FOX, "");
        });
  }

  /** Looks for new games by itself, and grades those that came; the older ones wait. */
  void look() {
    int before = stops.get();
    ask(
        () -> {
          if (player.isEmpty() || stops.get() != before) return;
          int had = mine().size();
          GamesOnShelf.Came last = came;
          gather();
          if (came != last) {
            show();
            if (!stopped && !grade(arrived(), visits())) return;
          }
          int more = mine().size() - had;
          if (more > 0) idle(End.NEW_GAMES, Integer.toString(more));
          else idle(End.NONE, "");
        });
  }

  /**
   * Fetches the player's new Fox games and takes in what lies new in the folders looked into.
   *
   * @return false when Fox could not be reached
   */
  private boolean gather() {
    List<OpeningImporter.Report> reports = new ArrayList<>();
    boolean reached = true;
    List<String> accounts = shelf.accounts(player);
    if (!accounts.isEmpty()) {
      OpeningImporter.Report fox = fetched(accounts, MORE_GAMES, shelf.lastFoxDay(player));
      reached = reached(fox);
      if (fox != null) reports.add(fox);
    }
    WatchedFolders folders = folders();
    for (WatchedFolders.Folder f : folders.all()) {
      if (stopped || !f.there()) continue;
      long at = clock.getAsLong();
      List<Path> fresh = KifuFiles.since(f.path(), f.seen());
      if (!fresh.isEmpty()) {
        OpeningImporter.Report files = added(fresh, f.name());
        if (files == null) continue;
        reports.add(files);
        if (files.cancelled()) continue; // the rest of them next time
      }
      folders.looked(f.path(), at);
    }
    GamesOnShelf.Came sum = GamesOnShelf.Came.of(reports).byItself();
    if (sum.added() > 0) came(sum);
    if (!reports.isEmpty()) read();
    return reached;
  }

  // ---- games come in

  /**
   * Takes in what was dropped or picked. Folders and archives become collections of their own.
   *
   * @param loose the collection for files that lie in neither
   */
  void bring(List<Path> files, String loose) {
    bring(files, loose, () -> {});
  }

  /**
   * @param after the files are not needed any more, whether they could be read or not
   */
  void bring(List<Path> files, String loose, Runnable after) {
    first(
        () -> {
          try {
            brought(files, loose, () -> {});
          } finally {
            after.run();
          }
        });
  }

  /**
   * @param whole done once every file was looked at
   */
  private void brought(List<Path> files, String loose, Runnable whole) {
    Map<String, List<Path>> collections = new LinkedHashMap<>();
    for (Path file : files) {
      collections.computeIfAbsent(collection(file, loose), k -> new ArrayList<>()).add(file);
    }
    List<OpeningImporter.Report> reports = new ArrayList<>();
    for (Map.Entry<String, List<Path>> c : collections.entrySet()) {
      if (stopped) break;
      OpeningImporter.Report report = added(c.getValue(), c.getKey());
      if (report == null && !stopped) {
        idle(End.FAILED, error);
        return;
      }
      if (report != null) reports.add(report);
      if (!choices.collections().isEmpty()) tickToo(c.getKey());
    }
    if (!stopped && reports.stream().noneMatch(OpeningImporter.Report::cancelled)) whole.run();
    arrived(reports);
  }

  /** Takes in a game that was copied, or the one on the board. */
  void take(String record, String label, String collection) {
    first(
        () -> {
          status(new Status(Work.ADDING, 0, 0, End.NONE, ""));
          OpeningImporter.Report report = load(source.take(record, label, collection));
          if (report == null) idle(End.FAILED, error);
          else arrived(List.of(report));
        });
  }

  /** A folder gives its name, an archive its own without the ending. */
  static String collection(Path file, String loose) {
    Path last = file.getFileName();
    String name = last == null ? "" : last.toString();
    if (Files.isDirectory(file)) return name.isEmpty() ? loose : name;
    boolean zip = name.toLowerCase(Locale.ROOT).endsWith(".zip");
    return zip && name.length() > 4 ? name.substring(0, name.length() - 4) : loose;
  }

  private OpeningImporter.Report added(List<Path> files, String collection) {
    status(new Status(Work.ADDING, 0, 0, End.NONE, ""));
    return load(
        source.add(
            files,
            collection,
            (done, total, added, name) ->
                view.status(new Status(Work.ADDING, added, 0, End.NONE, ""))));
  }

  private void came(GamesOnShelf.Came what) {
    came = what;
    joined = null;
  }

  private void arrived(List<OpeningImporter.Report> reports) {
    GamesOnShelf.Came now = GamesOnShelf.Came.of(reports);
    came(now);
    read();
    show();
    if (stopped) ended();
    else if (grade(arrived(), visits())) {
      status(
          new Status(
              Work.IDLE, now.added(), now.there(), End.ADDED, Integer.toString(now.failed())));
    }
  }

  /** The player's games among those that came last and are not graded. */
  private List<Integer> arrived() {
    if (came == null) return List.of();
    return shelf.waiting(player, visits()).stream().filter(came.ids()::contains).toList();
  }

  /** Takes the games that came last out again. */
  void undo() {
    first(
        () -> {
          if (came == null || !came.undo()) return;
          try {
            if (joined != null) left(joined);
            unearn(came.ids());
            source.remove(came.ids());
          } catch (IOException e) {
            LOG.warn("Could not take the games out again", e);
            idle(End.FAILED, message(e));
            return;
          }
          came(null);
          read();
          show();
          idle(End.NONE, "");
        });
  }

  /** The player says when a game was played. */
  void date(int game, LocalDate day) {
    correct(game, m -> m.withDate(day.toString()));
  }

  /**
   * The player says which side of a game that names nobody was theirs, or that it was the other.
   */
  void side(int game, boolean black) {
    correct(
        game,
        m -> {
          GameMetadata was = asCame.computeIfAbsent(game, id -> m);
          return m.withPlayers(
              black ? player : other(was.blackPlayer()),
              black ? other(was.whitePlayer()) : player,
              m.result());
        });
  }

  /** The name on the other side: not the player's own from an answer before. */
  private String other(String name) {
    return shelf.id(name).equals(shelf.id(player)) ? "" : name;
  }

  private void correct(int game, UnaryOperator<GameMetadata> better) {
    first(
        () -> {
          for (OpeningDatabase.GameRef g : shelf.games()) {
            if (g.id() != game) continue;
            try {
              unearn(Set.of(game));
              source.describe(game, better.apply(g.metadata()));
            } catch (IOException e) {
              LOG.warn("Could not correct a game", e);
              idle(End.FAILED, message(e));
              return;
            }
          }
          read(true);
          show();
          if (grade(arrived(), visits())) idle(End.NONE, "");
        });
  }

  /** What these games brought in goes out of the book; those that still count go in anew. */
  private void unearn(Set<Integer> games) {
    if (shown == null || !shown.me().equals(shelf.id(player))) return;
    for (MyGame g : shown.games()) {
      if (games.contains(g.id())) shown.unearn(kept(), g);
    }
  }

  /** None of the names in the games that came is the player's. */
  void noneOfThem() {
    first(
        () -> {
          if (came == null) return;
          came = came.noneOfThem();
          tellGames();
        });
  }

  /** One of the names in the games that came is the player's, too. */
  void alsoMe(String name) {
    first(
        () -> {
          if (came == null) return;
          Set<Integer> before = ids(mine());
          if (!joined(name)) return;
          Set<Integer> older = ids(mine());
          older.removeAll(before);
          older.removeAll(came.ids());
          came = came.andOlder(older.size());
          joined = name;
          show();
          if (grade(arrived(), visits())) idle(End.NONE, "");
        });
  }

  /** A name that was taken for the player's is somebody else's after all. */
  void notMe(String name) {
    first(
        () -> {
          try {
            left(name);
          } catch (IOException e) {
            LOG.warn("Could not save the names", e);
            idle(End.FAILED, message(e));
            return;
          }
          if (name.equals(joined)) joined = null;
          read();
          show();
          idle(End.NONE, "");
        });
  }

  /** Takes a name from the player, and what its games brought in with it. */
  private void left(String name) throws IOException {
    unearn(ids(shelf.under(name)));
    PlayerNames.leave(source.folder(), name);
    shelf.named();
  }

  private static Set<Integer> ids(List<OpeningDatabase.GameRef> games) {
    return games.stream()
        .map(OpeningDatabase.GameRef::id)
        .collect(Collectors.toCollection(HashSet::new));
  }

  /** The player has another name on Fox: its games come in as theirs. */
  void account(String name) {
    first(
        () -> {
          OpeningImporter.Report report = fetched(List.of(name), FIRST_GAMES, null);
          read();
          // the same name in somebody's kifus is no account
          if (shelf.under(name).stream().noneMatch(ProgressShelf::fox)) {
            if (stopped) ended();
            else idle(reached(report) ? End.NOBODY : End.NO_FOX, name);
            return;
          }
          int added = report == null ? 0 : report.gamesAdded();
          if (added > 0) came(GamesOnShelf.Came.of(List.of(report)).byItself());
          if (!joined(name)) return;
          show();
          if (stopped) ended();
          else if (grade(shelf.waiting(player, visits()), visits())) {
            idle(End.NEW_GAMES, Integer.toString(added));
          }
        });
  }

  /** Makes a name one more of the player's. */
  private boolean joined(String name) {
    if (shelf.id(name).equals(shelf.id(player))) return true;
    try {
      PlayerNames.join(source.folder(), List.of(player, name));
    } catch (IOException e) {
      LOG.warn("Could not save the names", e);
      idle(End.FAILED, message(e));
      return false;
    }
    shelf.named();
    List<Name> names = shelf.names();
    tell(() -> view.names(names));
    return true;
  }

  /** Takes a folder in and looks into it for new kifus from now on. */
  void watch(Path folder) {
    first(
        () -> {
          long at = clock.getAsLong();
          if (KifuFiles.since(folder, 0).isEmpty()) {
            folders().looked(folder, at);
            tellGames();
            idle(End.NONE, "");
          } else {
            folders().looked(folder, 0);
            brought(List.of(folder), "", () -> folders().looked(folder, at));
          }
        });
  }

  void unwatch(Path folder) {
    first(
        () -> {
          folders().forget(folder);
          tellGames();
        });
  }

  /** Games were graded elsewhere: shows what they change. */
  void refresh() {
    ask(
        () -> {
          read(true);
          show();
        });
  }

  /**
   * The player is back at the window: shows what they trained meanwhile, what the explorer took in,
   * and the new day when one has begun.
   */
  void returned() {
    ask(
        () -> {
          boolean other = shelf != null && source.changes() != changesRead;
          if (other) read(true); // the explorer has taken games in, or out
          if (other
              || shown != null
                  && (!today.get().equals(shown.today())
                      || training.get().answers().size() != trainedShown
                      || !shown.trained().containsAll(PlayDays.open(kept()).days()))) {
            show();
          }
        });
  }

  /** Whether the engine is grading for the window; asked from any thread. */
  boolean grading() {
    return run != null;
  }

  /** Fetches the games of a Fox player who is not in the library, and makes them the player. */
  void fetchPlayer(String account) {
    halt();
    ask(
        () -> {
          boolean reached = reached(fetched(List.of(account), FIRST_GAMES, null));
          read();
          if (shelf.count(account) == 0) {
            if (stopped) ended();
            else idle(reached ? End.NOBODY : End.NO_FOX, account);
            return;
          }
          become(account);
          show();
          if (stopped) ended();
          else if (grade(shelf.waiting(player, visits()), visits())) {
            idle(End.NEW_GAMES, Integer.toString(mine().size()));
          }
        });
  }

  /** Takes only some collections for the list of players, or all of them again. */
  void tick(Set<Integer> collections) {
    first(
        () -> {
          choose(choices.withCollections(collections));
          readTicked();
          people(shelf.library(id -> true));
          idle(End.NONE, "");
        });
  }

  void depth(int depth) {
    first(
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
    first(
        () -> {
          OpeningImporter.Report report = added(files, collection);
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
          else status(addedStatus(report));
        });
  }

  private static Status addedStatus(OpeningImporter.Report report) {
    return new Status(
        Work.IDLE,
        report.gamesAdded(),
        report.duplicates(),
        End.ADDED,
        Integer.toString(report.failedGames()));
  }

  /** Hangs players on the wall: those the library does not know are looked for on Fox. */
  void hang(List<String> names) {
    first(
        () -> {
          List<String> unknown = names.stream().filter(n -> shelf.count(n) < RIVAL_GAMES).toList();
          boolean reached = unknown.isEmpty() || reached(fetched(unknown, RIVAL_GAMES, null));
          read();
          List<String> here = names.stream().filter(n -> shelf.count(n) > 0).toList();
          rivals().add(here);
          show();
          if (stopped) {
            ended();
            return;
          }
          if (!gradeSome(here)) return;
          List<String> gone = names.stream().filter(n -> shelf.count(n) == 0).toList();
          if (gone.isEmpty()) hung(here.size());
          else idle(reached ? End.NOBODY : End.NO_FOX, String.join(", ", gone));
        });
  }

  private void hung(int count) {
    status(new Status(Work.IDLE, count, 0, End.HUNG, ""));
  }

  /** The player, who is between two houses, chooses one of them. */
  void join(House house) {
    first(
        () -> {
          String me = shelf.id(player);
          register().join(me, house);
          houses = register().settle(houses, shelf.others(me));
          people();
        });
  }

  /** Takes a player's plate down again; one that hangs there by itself stays. */
  void takeDown(String id) {
    first(
        () -> {
          Rivals rivals = rivals();
          rivals.remove(rivals.names().stream().filter(n -> shelf.id(n).equals(id)).toList());
          show();
          idle(End.NONE, ""); // no longer "1 plate hung up"
        });
  }

  /** Grades what is left in the ticked collections, one game of each player in turn. */
  void gradeAll() {
    ask(
        () -> {
          List<Integer> ids = new ArrayList<>();
          for (OpeningDatabase.GameRef g : counted()) if (shelf.waits(g, visits())) ids.add(g.id());
          Map<Integer, List<String>> players = new HashMap<>();
          for (OpeningDatabase.GameRef g : shelf.games()) {
            players.put(
                g.id(),
                List.of(shelf.id(g.metadata().blackPlayer()), shelf.id(g.metadata().whitePlayer()))
                    .stream()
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
            if (shelf.plays(g, id) && shelf.waits(g, visits())) ids.add(g.id());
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
    first(
        () -> {
          try {
            naming.write();
          } catch (IOException e) {
            LOG.warn("Could not save the names", e);
            idle(End.FAILED, message(e));
            return;
          }
          shelf.named();
          List<Name> names = shelf.names();
          tell(() -> view.names(names));
          show();
          idle(End.NONE, "");
        });
  }

  /** Ends what is going on; what was fetched and graded so far stays. */
  void stop() {
    stops.incrementAndGet();
    halt();
  }

  private void halt() {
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

  /** Asks for something the user waits for, even when a long grading is under way. */
  private void first(Runnable work) {
    urgent.add(work);
    RatingRun r = run;
    if (r != null) r.stop();
    ask(this::urgent);
  }

  private void urgent() {
    for (Runnable next = urgent.poll(); next != null && !closed; next = urgent.poll()) next.run();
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

  /** Where the player's book and everything else of Progress is kept. */
  private Path kept() {
    return source.folder().resolve(Progress.FOLDER);
  }

  private Rivals rivals() {
    return Rivals.open(kept());
  }

  private HouseRegister register() {
    return HouseRegister.open(kept());
  }

  private WatchedFolders folders() {
    return WatchedFolders.open(kept());
  }

  private void tellGames() {
    ProgressGames all =
        GamesOnShelf.all(shelf, player, folders(), PlayerNames.read(source.folder()), came);
    tell(() -> view.games(all));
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
    read(false);
  }

  /**
   * @param quiet without saying so: it happened by itself, in the background
   */
  private void read(boolean quiet) {
    if (!quiet) status(Status.READING);
    long startedAt = clock.getAsLong();
    boolean early = false;
    if (shelf == null) shelf = new ProgressShelf(source, grading.store().get(), people);
    try {
      changesRead = source.changes();
      shelf.put(source.games(Set.of()), today.get());
      kifus = source.collections();
      int done = 0;
      Set<OpeningDatabase.GameRef> order = new LinkedHashSet<>(mine());
      int own = order.size();
      order.addAll(shelf.games());
      int at = 0;
      for (OpeningDatabase.GameRef g : order) {
        if (closed) return;
        if (at++ >= own && own > 0 && !early && clock.getAsLong() - startedAt > PATIENCE_MILLIS) {
          early = true;
          show(true);
        }
        if (shelf.look(g) && ++done % 400 == 0 && !quiet) {
          status(new Status(Work.READING, done, shelf.games().size(), End.NONE, ""));
        }
      }
    } catch (IOException e) {
      LOG.warn("Could not read the library", e);
    }
    readTicked();
    List<Name> names = shelf.names();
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
    if (ticked.isEmpty()) return shelf.games();
    return shelf.games().stream().filter(g -> inTicked.contains(g.id())).toList();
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
      all = shelf.names(source.games(of));
    } catch (IOException e) {
      LOG.warn("Could not read the new collection", e);
      return List.of();
    }
    String me = shelf.id(player);
    int least = all.size() <= SMALL_FOLDER ? 1 : FOLDER_GAMES;
    return all.stream()
        .filter(n -> n.games() >= least && !n.id().equals(me))
        .limit(FOLDER_PLAYERS)
        .map(Name::name)
        .toList();
  }

  /** The player's games, newest first. */
  private List<OpeningDatabase.GameRef> mine() {
    return shelf.of(player);
  }

  /** Fetches games; null when they did not come. */
  private OpeningImporter.Report fetched(List<String> accounts, int most, LocalDate from) {
    status(new Status(Work.FETCHING, 0, 0, End.NONE, ""));
    Fetch f =
        source.fetch(
            accounts,
            most,
            from,
            (done, total, added, account) ->
                view.status(new Status(Work.FETCHING, added, 0, End.NONE, "")));
    return load(f);
  }

  private static boolean reached(OpeningImporter.Report report) {
    return report != null
        && (report.failedGames() == 0 || report.gamesAdded() > 0 || report.nobody());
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

  /** Grades the newest games of people who have hardly any grade, not deeply: they are many. */
  private boolean gradeSome(List<String> names) {
    List<Integer> ids = shelf.missing(names, RIVAL_GAMES);
    return grade(ids, Math.min(visits(), PlayerStrengthChoices.DEPTHS[0]));
  }

  /** Grades games; false when it did not get through (and the view was told). */
  private boolean grade(List<Integer> ids, int visits) {
    if (ids.isEmpty()) return true;
    String[] error = new String[1];
    Set<Integer> done = new HashSet<>();
    List<Integer> left = ids;
    while (!left.isEmpty()) {
      status(new Status(Work.GRADING, done.size(), ids.size(), End.NONE, ""));
      RatingRun r = grading(left, visits, ids.size(), done, error);
      run = r;
      try {
        if (stopped || !urgent.isEmpty()) r.stop();
        r.run(true);
      } finally {
        run = null;
      }
      if (stopped || error[0] != null || urgent.isEmpty()) break;
      boolean inside = paused; // rivals are graded while the player's own games wait
      paused = true;
      try {
        urgent();
      } finally {
        paused = inside;
      }
      if (stopped) break;
      left = ids.stream().filter(id -> !done.contains(id)).toList();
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

  /**
   * A run through games.
   *
   * @param all how many there were when it began
   * @param done takes the games it is through with
   * @param error its first place takes why it broke off
   */
  private RatingRun grading(
      List<Integer> ids, int visits, int all, Set<Integer> done, String[] error) {
    return new RatingRun(
        ids,
        source,
        grading.store().get(),
        grading.starter(),
        visits,
        grading.network().get(),
        new RatingRun.Listener() {
          @Override
          public void rated(int gameId, GameRating rating, boolean analysed) {
            if (!analysed) return;
            shelf.rated(gameId, rating);
            counted(gameId);
            // in a large library working it all out takes a while: it stays a small part
            long pause = Math.max(REFRESH_MILLIS, 10 * showTook);
            if (done.size() == 1 || clock.getAsLong() - shownAt >= pause) show();
          }

          @Override
          public void unrated(int gameId, Unrated why) {
            shelf.unrated(gameId, why);
            counted(gameId);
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

          private void counted(int gameId) {
            done.add(gameId);
            String left = minutesLeft(clock.getAsLong() - startedAt, searched, ids.size());
            status(new Status(Work.GRADING, done.size(), all, End.NONE, left));
          }
        },
        true);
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
    Progress.Library all = shelf.library(id -> true);
    if (!early) people(all);
    if (!early && run == null) tellGames();
    String id = shelf.id(player);
    if (id.isEmpty() || mine().isEmpty()) {
      if (!early) tell(view::nobody);
      return;
    }
    Training.Log trained = training.get();
    trainedShown = trained.answers().size();
    Progress p = all.of(id, today.get(), kept(), trained, run == null && !paused && !early);
    shownAt = clock.getAsLong();
    showTook = shownAt - startedAt;
    String name = player;
    shown = p;
    if (p != null) {
      tell(() -> view.progress(name, p));
      return;
    }
    if (early) return;
    int waiting = shelf.waiting(player, Integer.MAX_VALUE).size();
    tell(() -> view.nothingGraded(name, waiting));
  }

  /** Works out everybody's figures and shows them. */
  private void people(Progress.Library all) {
    Progress.Library of = ticked.isEmpty() ? all : shelf.library(inTicked::contains);
    table = of.table();
    tracks = of.tracks();
    String me = shelf.id(player);
    houses = register().settle(shelf.houses(all.tracks(), me), shelf.others(me));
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
      if (shelf.rating(g.id()) != null) graded++;
      if (!g.hasRecord()) noRecord++;
      if (!shelf.waits(g, visits())) continue;
      waiting++;
      left.merge(shelf.id(g.metadata().blackPlayer()), 1, Integer::sum);
      left.merge(shelf.id(g.metadata().whitePlayer()), 1, Integer::sum);
    }
    List<ProgressPeople.Person> people = new ArrayList<>();
    for (Name n : shelf.names(counted)) {
      people.add(
          new ProgressPeople.Person(
              n.id(), n.name(), n.games(), left.getOrDefault(n.id(), 0), rated.get(n.id())));
    }
    Set<String> hung = new HashSet<>();
    for (String name : rivals().names()) hung.add(shelf.id(name));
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
            shelf.id(player),
            hung,
            tracks,
            houses);
    tell(() -> view.people(told));
  }
}
