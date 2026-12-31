package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.gui.ProgressFeed.End;
import featurecat.lizzie.gui.ProgressFeed.Work;
import featurecat.lizzie.house.House;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.progress.Games;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Training;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.GameEngine;
import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerNames;
import featurecat.lizzie.rating.RatingRun;
import featurecat.lizzie.rating.RatingStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgressFeedTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  /** How often {@link #wandering} goes anywhere on the board. */
  private static final double FAR = 0.19;

  @TempDir Path dir;

  private final Map<Integer, String> records = new HashMap<>();
  private final List<OpeningDatabase.GameRef> games = new ArrayList<>();
  private final Map<Integer, Set<Integer>> kifus = new TreeMap<>();
  private Training.Log training = Training.Log.NONE;
  private LocalDate today = TODAY;
  private final Heard view = new Heard();
  private final Library library = new Library();
  private RatingStore store;
  private long now;
  private long loadTakes;
  private Executor worker = Runnable::run;
  private RatingRun.EngineStarter engine = () -> new GameEngine(new FakeKataGo());

  /** What the window was told last. */
  private static final class Heard implements ProgressFeed.View {
    List<ProgressFeed.Name> names = List.of();
    String player;
    Progress progress;
    int waiting = -1;
    boolean nobody;
    ProgressPeople people;
    ProgressGames games;
    int shown;
    final List<ProgressFeed.Status> statuses = new ArrayList<>();
    final List<Double> searched = java.util.Collections.synchronizedList(new ArrayList<>());
    Runnable onStatus = () -> {};

    @Override
    public void names(List<ProgressFeed.Name> n) {
      names = n;
    }

    @Override
    public void people(ProgressPeople p) {
      people = p;
    }

    @Override
    public void progress(String name, Progress p) {
      player = name;
      progress = p;
      shown++;
    }

    @Override
    public void nothingGraded(String name, int games) {
      player = name;
      waiting = games;
    }

    @Override
    public void nobody() {
      nobody = true;
    }

    @Override
    public void games(ProgressGames g) {
      games = g;
    }

    @Override
    public void status(ProgressFeed.Status s) {
      statuses.add(s);
      onStatus.run();
    }

    @Override
    public void searched(double games) {
      searched.add(games);
    }

    ProgressFeed.Status last() {
      return statuses.get(statuses.size() - 1);
    }

    List<Work> work() {
      return statuses.stream().map(ProgressFeed.Status::work).distinct().toList();
    }
  }

  private final class Library implements ProgressFeed.Source {
    List<String> asked;
    LocalDate from;
    Runnable brings = () -> {};
    boolean unreachable;

    /** Whether Stop was pressed before all of it was in. */
    boolean cut;

    final List<String> collections = new ArrayList<>();
    int changes;

    @Override
    public Path folder() {
      return dir;
    }

    @Override
    public int changes() {
      return changes;
    }

    @Override
    public List<OpeningDatabase.Collection> collections() {
      List<OpeningDatabase.Collection> all = new ArrayList<>();
      kifus.forEach(
          (id, in) -> all.add(new OpeningDatabase.Collection(id, "kifus " + id, in.size())));
      return all;
    }

    @Override
    public List<OpeningDatabase.GameRef> games(Set<Integer> collections) {
      if (collections.isEmpty()) return List.copyOf(games);
      return games.stream()
          .filter(g -> collections.stream().anyMatch(c -> kifus.get(c).contains(g.id())))
          .toList();
    }

    @Override
    public ProgressFeed.Fetch add(
        List<Path> files, String collection, OpeningImporter.Progress progress) {
      collections.add(collection);
      return coming();
    }

    @Override
    public ProgressFeed.Fetch take(String record, String label, String collection) {
      collections.add(collection);
      return coming();
    }

    @Override
    public void describe(int id, GameMetadata metadata) {
      games.replaceAll(
          g -> g.id() == id ? new OpeningDatabase.GameRef(id, metadata, g.hasRecord()) : g);
    }

    @Override
    public void remove(Set<Integer> ids) {
      games.removeIf(g -> ids.contains(g.id()));
    }

    @Override
    public String load(int gameId) {
      now += loadTakes;
      return records.get(gameId);
    }

    @Override
    public ProgressFeed.Fetch fetch(
        List<String> accounts, int most, LocalDate day, OpeningImporter.Progress progress) {
      asked = accounts;
      from = day;
      return coming();
    }

    private ProgressFeed.Fetch coming() {
      Set<Integer> before = new TreeSet<>(games.stream().map(g -> g.id()).toList());
      if (!unreachable) brings.run();
      List<Integer> ids =
          games.stream().map(g -> g.id()).filter(id -> !before.contains(id)).toList();
      return new ProgressFeed.Fetch() {
        @Override
        public OpeningImporter.Report await() {
          return new OpeningImporter.Report(
              1, ids.size(), 0, unreachable ? 1 : 0, cut, List.of(), ids);
        }

        @Override
        public void cancel() {}
      };
    }
  }

  private void add(int id, String day, String black, String white, String source, String extra) {
    // every game a different length: the same record would be the same game
    String record = FakeKataGo.game(100 + id, black, white, "B+R", extra);
    records.put(id, record);
    games.add(
        0,
        new OpeningDatabase.GameRef(
            id,
            new GameMetadata(
                black, white, "", "", day, "", "", "", "B+R", 19, 19, "Chinese", 7.5, 0, source),
            true));
  }

  private ProgressFeed feed() {
    return new ProgressFeed(
        library,
        () -> PlayerDirectory.of(List.of(PlayerNames.read(dir)), List.of()),
        () -> training,
        new ProgressFeed.Grading(
            () -> engine.start(),
            () -> "net",
            () -> store == null ? RatingStore.open(dir.resolve(RatingEngine.FOLDER)) : store),
        () -> today,
        () -> now,
        worker,
        Runnable::run,
        view);
  }

  @Test
  void anOpenedLibraryOffersEverybodyAndAsksWhoIsThere() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    add(2, "2026-12-02", "Lee", "ME", "a.sgf", "");
    add(3, "2026-12-03", "Park", "Lee", "a.sgf", "");

    feed().open("");

    assertEquals("Lee", view.names.get(0).name());
    assertEquals(3, view.names.get(0).games());
    assertEquals(2, view.names.get(1).games(), "spellings of one name are one player");
    assertTrue(view.nobody);
    assertEquals(End.NONE, view.last().end());
  }

  @Test
  void aPlayerWithoutAGradeSeesHowManyGamesCanBeGraded() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    add(2, "2026-12-02", "me", "Lee", "a.sgf", "HA[2]AB[dd][pp]");
    add(3, "2026-12-03", "Park", "Lee", "a.sgf", "");

    feed().open("me");

    assertEquals("me", view.player);
    assertEquals(1, view.waiting, "a handicap game cannot be graded, a game of others is not mine");
    assertNull(view.progress);
  }

  @Test
  void anUpdateFetchesSinceTheLastFoxGameAndGradesTheNewestFirst() {
    add(1, "2026-12-01", "me", "Lee", "fox:me:1", "");
    add(2, "2026-12-05", "Lee", "me", "fox:me:2", "");
    library.brings = () -> add(3, "2026-12-20", "me", "Park", "fox:me:3", "");
    ProgressFeed feed = feed();
    feed.open("me");

    feed.update();

    assertEquals(List.of("me"), library.asked);
    assertEquals(LocalDate.of(2026, 12, 4), library.from, "the last day may have brought more");
    assertEquals(List.of(1, 2, 3), view.progress.games().stream().map(MyGame::id).toList());
    assertTrue(view.shown >= 2, "the first grade shows at once");
    assertEquals(List.of(Work.READING, Work.IDLE, Work.FETCHING, Work.GRADING), view.work());
    assertEquals(End.NEW_GAMES, view.last().end());
    assertEquals("1", view.last().detail());

    library.brings = () -> {};
    feed.update();
    assertEquals(End.UP_TO_DATE, view.last().end());
  }

  @Test
  void theFirstGameShownIsTheNewest() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    add(2, "2026-12-05", "Lee", "me", "a.sgf", "");
    ProgressFeed feed = feed();
    List<Integer> first = new ArrayList<>();
    view.onStatus =
        () -> {
          if (first.isEmpty() && view.progress != null) {
            view.progress.games().forEach(g -> first.add(g.id()));
          }
        };
    feed.open("me");
    feed.update();
    assertEquals(List.of(2), first);
    assertNull(library.asked, "no Fox game, nothing to fetch");
  }

  @Test
  void gamesHereAreGradedEvenWhenFoxDoesNotAnswer() {
    add(1, "2026-12-01", "me", "Lee", "fox:me:1", "");
    library.unreachable = true;
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    assertEquals(1, view.progress.games().size());
    assertEquals(End.NO_FOX, view.last().end());
  }

  @Test
  void whatWasGradedBeforeAStopStays() {
    for (int id = 1; id <= 6; id++) add(id, "2026-12-0" + id, "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    view.onStatus =
        () -> {
          if (view.last().work() == Work.GRADING && view.last().done() == 2) feed.stop();
        };
    feed.update();
    assertEquals(End.STOPPED, view.last().end());
    assertEquals(2, view.progress.games().size());

    view.onStatus = () -> {};
    feed.update();
    assertEquals(6, view.progress.games().size());
  }

  @Test
  void aFoxPlayerIsFetchedAndBecomesThePlayer() {
    add(1, "2026-12-01", "Kim", "Lee", "a.sgf", "");
    library.brings = () -> add(2, "2026-12-20", "newcomer", "Park", "fox:newcomer:2", "");
    ProgressFeed feed = feed();
    feed.open("");
    feed.fetchPlayer("newcomer");
    assertEquals("newcomer", view.player);
    assertEquals(1, view.progress.games().size());
    assertNull(library.from);

    library.brings = () -> {};
    feed.fetchPlayer("nobody here");
    assertEquals(End.NOBODY, view.last().end());
    assertEquals("nobody here", view.last().detail());
    assertEquals("newcomer", view.player);
  }

  @Test
  void anEngineThatDoesNotStartSaysWhy() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    engine =
        () -> {
          throw new IOException("no engine");
        };
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    assertEquals(End.FAILED, view.last().end());
    assertEquals("no engine", view.last().detail());
  }

  @Test
  void gradesFromBeforeTheCourseOfAGameWasKeptAreMadeAgain() throws IOException {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    GameRating.Side side = new GameRating.Side(3, 60, 0.4, 0.7, 1.5, 0.05);
    RatingStore.open(dir.resolve(RatingEngine.FOLDER))
        .add(
            new GameRating(
                RatingStore.digest(records.get(1)), 101, 101, 48, "old", side, side, null));
    ProgressFeed feed = feed();
    feed.open("me");
    assertNull(view.progress.games().get(0).rating().story());
    feed.update();
    assertNotNull(view.progress.games().get(0).rating().story());
    assertEquals(End.UP_TO_DATE, view.last().end());
  }

  @Test
  void aClosedFeedIsSilent() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.close();
    feed.open("me");
    assertTrue(view.statuses.isEmpty());
  }

  @Test
  void theMinutesLeftComeFromWhatWasSearchedInSteadySteps() {
    assertEquals("", ProgressFeed.minutesLeft(60_000, 0.5, 78)); // too early to say
    assertEquals("20", ProgressFeed.minutesLeft(30_000, 2, 78)); // 19 minutes
    assertEquals("4", ProgressFeed.minutesLeft(120_000, 4, 12));
    assertEquals("1", ProgressFeed.minutesLeft(120_000, 12, 12));
    assertEquals("120", ProgressFeed.minutesLeft(60_000, 2, 250)); // 124 minutes
  }

  @Test
  void aLargeLibraryShowsThePlayersOwnGamesBeforeAllOthersAreRead() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    for (int i = 2; i < 8; i++) add(i, "2026-12-0" + i, "Park", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    view.shown = 0;

    feed().open("me");
    assertEquals(1, view.shown, "read at once, shown once");

    view.shown = 0;
    loadTakes = 1000;
    feed().open("me");
    assertEquals(2, view.shown, "shown early, and again with everybody");
  }

  /** A game of a collection. */
  private void in(int collection, int id, String black, String white) {
    add(id, "2026-12-0" + (1 + id % 9), black, white, "a.sgf", "");
    kifus.computeIfAbsent(collection, k -> new TreeSet<>()).add(id);
  }

  @Test
  void oldGamesFillTheGraphsButEarnNothing() {
    for (int id = 1; id <= 6; id++) add(id, "2026-12-0" + id, "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    assertEquals(6, view.progress.games().size());
    assertEquals(0, view.progress.ledger().points());
    assertEquals(0, view.progress.ledger().badges());

    add(7, "2026-12-23", "me", "Lee", "a.sgf", "");
    feed.open("me");
    feed.update();
    assertTrue(view.progress.ledger().points() >= 300, "a game of today earns");
    assertEquals(TODAY, view.progress.ledger().since());
  }

  @Test
  void everybodyIsListedWithWhatIsLeftToGrade() {
    in(1, 1, "me", "Lee");
    in(1, 2, "Park", "Lee");
    in(2, 3, "Kim", "Lee");
    ProgressFeed feed = feed();
    feed.open("me");
    assertEquals(4, view.people.all().size());
    assertEquals("Lee", view.people.all().get(0).name());
    assertEquals(3, view.people.all().get(0).waiting());
    assertEquals(3, view.people.waiting());

    feed.gradePlayer("park");
    assertEquals(1, view.people.graded());
    assertEquals(End.GRADED, view.last().end());
    assertNotNull(view.people.person("park").rated());
    assertNull(view.people.person("kim").rated());

    feed.gradeAll();
    assertEquals(3, view.people.graded());
    assertEquals(0, view.people.waiting());
  }

  @Test
  void onlyTheTickedKifusCountForTheListButThePlayerKeepsAllGames() {
    in(1, 1, "me", "Lee");
    in(2, 2, "me", "Kim");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.gradeAll();
    feed.tick(Set.of(2));
    assertEquals(
        List.of("Kim", "me"),
        view.people.all().stream().map(ProgressPeople.Person::name).sorted().toList());
    assertEquals(Set.of(2), view.people.ticked());
    feed.open("me");
    assertEquals(2, view.progress.games().size());
    assertEquals(Set.of(2), view.people.ticked(), "kept for the next time");

    kifus.remove(2);
    feed.open("me");
    assertEquals(Set.of(), view.people.ticked(), "a collection that is gone is not asked for");
    assertEquals(3, view.people.all().size());
  }

  @Test
  void addedKifusShowEvenWhenOtherOnesWereTicked() {
    in(1, 1, "me", "Lee");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.tick(Set.of(1));
    library.brings =
        () -> {
          in(2, 2, "Park", "Kim");
          in(2, 3, "Park", "Kim");
        };
    feed.add(List.of(dir), "kifus 2", false);
    assertEquals(End.ADDED, view.last().end());
    assertEquals(2, view.last().done());
    assertEquals(4, view.people.all().size());
  }

  @Test
  void everybodyWithGamesEnoughHasAHouseWhicheverKifusCount() {
    for (int i = 1; i <= 24; i++) in(1, i, "me", i <= 21 ? "Lee" : "Park");
    in(2, 25, "Kim", "Park");
    ProgressFeed feed = feed();
    feed.open("me");
    assertTrue(view.people.houses().members().isEmpty(), "nobody's level is known yet");
    assertEquals(24, view.people.houses().games());

    feed.update();
    assertEquals(
        List.of("Lee", "me"),
        view.people.houses().members().stream().map(m -> m.name()).sorted().toList());
    House mine = view.people.houses().member("me").house();

    feed.tick(Set.of(2));
    assertEquals(mine, view.people.houses().member("me").house());
  }

  @Test
  void aHouseThePlayerChoseIsKept() {
    for (int i = 1; i <= 24; i++) {
      in(1, i, "me", "Lee");
      records.put(i, wandering(i));
    }
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    Houses.Member me = view.people.houses().member("me");
    House other = me.other();
    assertNotNull(other, me.sorting() + " leaves no room for doubt");

    feed.join(other);
    assertEquals(other, view.people.houses().member("me").house());
    feed().open("me");
    assertEquals(other, view.people.houses().member("me").house());
  }

  @Test
  void theHouseStaysWhenAnotherNameIsJoined() {
    for (int i = 1; i <= 24; i++) {
      in(1, i, "me", "Lee");
      records.put(i, wandering(i));
    }
    in(1, 25, "Real Name", "Lee");
    records.put(25, wandering(25));
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    House other = view.people.houses().member("me").other();
    feed.join(other);

    feed.join("Real Name", "me");
    Houses all = view.people.houses();
    assertEquals("Real Name", all.member(all.me()).name());
    assertEquals(other, all.member(all.me()).house());
  }

  @Test
  void aRankInTheRecordsIsLevelEnoughForAHouse() {
    for (int i = 1; i <= 20; i++) {
      in(1, i, "me", "Lee");
      games.set(0, ranked(games.get(0), i < 20 ? "" : "3段", "3段"));
    }
    feed().open("me");
    Houses all = view.people.houses();
    assertEquals(2, all.members().size(), "though nothing is graded");
    assertEquals(20, all.member("me").sorting().games(), "a rank counts for games without one");
  }

  private static OpeningDatabase.GameRef ranked(
      OpeningDatabase.GameRef g, String black, String white) {
    GameMetadata m = g.metadata();
    return new OpeningDatabase.GameRef(
        g.id(),
        new GameMetadata(
            m.blackPlayer(),
            m.whitePlayer(),
            black,
            white,
            m.date(),
            "",
            "",
            "",
            m.result(),
            19,
            19,
            m.rules(),
            7.5,
            0,
            m.source()),
        true);
  }

  /** A game that goes far now and then, between those who always do and those who never do. */
  private static String wandering(int seed) {
    java.util.Random random = new java.util.Random(seed);
    StringBuilder sgf = new StringBuilder("(;GM[1]SZ[19]KM[7.5]RU[Chinese]PB[me]PW[Lee]RE[B+R]");
    Set<Integer> taken = new java.util.HashSet<>();
    int x = 9;
    int y = 9;
    while (taken.size() < 120) {
      boolean far = random.nextDouble() < FAR;
      int nx = far ? random.nextInt(19) : x + random.nextInt(5) - 2;
      int ny = far ? random.nextInt(19) : y + random.nextInt(5) - 2;
      if (nx < 0 || ny < 0 || nx > 18 || ny > 18 || !taken.add(19 * ny + nx)) continue;
      x = nx;
      y = ny;
      sgf.append(taken.size() % 2 == 1 ? ";B[" : ";W[");
      sgf.append((char) ('a' + x)).append((char) ('a' + y)).append(']');
    }
    return sgf.append(')').toString();
  }

  @Test
  void aListOfNamesIsHungOnTheWallAndLookedForOnFox() {
    in(1, 1, "me", "Lee");
    library.brings = () -> add(9, "2026-12-20", "Shin", "Park", "fox:Shin:9", "");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();

    feed.hang(List.of("Shin", "nobody here"));

    assertEquals(List.of("Shin", "nobody here"), library.asked);
    assertEquals(End.NOBODY, view.last().end());
    assertEquals("nobody here", view.last().detail());
    assertTrue(view.progress.wall().stream().anyMatch(p -> p.name().equals("Shin")));
    assertTrue(view.people.hung().contains("shin"));

    library.brings = () -> {};
    feed.hang(List.of("Lee"));
    assertEquals(End.HUNG, view.last().end());
    assertEquals(1, view.last().done());

    feed.takeDown("shin");
    assertTrue(view.people.hung().stream().noneMatch("shin"::equals));
    assertEquals(End.NONE, view.last().end(), "nothing says any more that a plate was hung up");
    feed.open("me");
    assertTrue(view.people.hung().contains("lee"), "plates are kept");
  }

  @Test
  void aFolderHangsEverybodyInIt() {
    in(1, 1, "me", "Lee");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings =
        () -> {
          in(2, 2, "Park", "Kim");
          in(2, 3, "Shin", "me");
        };
    feed.add(List.of(dir), "kifus 2", true);
    assertEquals(Set.of("park", "kim", "shin"), view.people.hung(), "but not the player");
    assertEquals(End.HUNG, view.last().end());
    assertEquals(3, view.last().done());
    assertEquals(2, view.people.graded(), "their games are graded at once");
  }

  @Test
  void twoNamesOfOnePersonAreJoined() {
    in(1, 1, "me", "Lee");
    in(1, 2, "me", "Lee2");
    ProgressFeed feed = feed();
    feed.open("me");
    assertEquals(3, view.people.all().size());
    feed.join("Lee", "Lee2");
    assertEquals(2, view.people.all().size());
    assertEquals(2, view.people.person(view.people.all().get(1).id()).games());
    feed.names("");
    assertEquals(3, view.people.all().size());
  }

  @Test
  void whatWasEarnedStaysWhenThePlayerIsShownUnderAnotherName() {
    in(1, 1, "me", "Lee");
    in(1, 2, "Real Name", "Kim");
    in(1, 3, "Real Name", "Park");
    training = Games.puzzles(TODAY.minusDays(9), 10, 12);
    Games.since(dir.resolve(Progress.FOLDER), "me", TODAY.minusDays(9));
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    long points = view.progress.ledger().points();
    assertTrue(points > 12_000, "ten days of puzzles: " + points);
    // on the page of players: "Real Name" has more games and gives the person its name
    feed.join("Real Name", "me");
    assertEquals("Real Name", view.progress.name());
    assertEquals(TODAY.minusDays(9), view.progress.ledger().since());
    assertTrue(view.progress.ledger().points() >= points);
    assertEquals(List.of(), view.progress.fresh(), "nothing of it is news");
    // and it is still theirs when the names are taken apart again
    feed.names("");
    assertEquals("me", view.progress.name());
    assertEquals(points, view.progress.ledger().points());
  }

  @Test
  void aDeeperSearchLooksAtShallowGradesAgain() {
    in(1, 1, "me", "Lee");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.depth(0);
    feed.gradeAll();
    assertEquals(0, view.people.waiting());
    feed.depth(1);
    assertEquals(1, view.people.waiting());
    assertEquals(1, view.people.depth());
  }

  @Test
  void trainingEarnsFromTheFirstDayOn() {
    in(1, 1, "me", "Lee");
    training = Games.puzzles(TODAY.minusDays(1), 2, 12);
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    assertEquals(12 * 100, view.progress.ledger().on(TODAY).training());
    assertEquals(1, view.progress.ledger().days().size(), "yesterday was before the first day");
  }

  @Test
  void whatWasTrainedWhileTheWindowWasOpenShowsOnReturn() {
    in(1, 1, "me", "Lee");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    long before = view.progress.ledger().points();
    Progress same = view.progress;
    feed.returned();
    assertSame(same, view.progress, "nothing was trained, so nothing is worked out again");
    training = Games.puzzles(TODAY, 1, 5);
    feed.returned();
    assertTrue(view.progress.ledger().points() >= before + 500);
    today = TODAY.plusDays(1);
    feed.returned();
    assertEquals(today, view.progress.today(), "a new day has begun");
    featurecat.lizzie.progress.PlayDays.open(dir.resolve(Progress.FOLDER)).add(today);
    feed.returned();
    assertTrue(view.progress.streak().today());
  }

  @Test
  void gamesThatCameInThroughTheExplorerShowOnReturn() {
    in(1, 1, "me", "Lee");
    ProgressFeed feed = feed();
    feed.open("me");
    int before = view.games.rows().size();
    in(2, 2, "me", "Kim");
    library.changes++;
    feed.returned();
    assertEquals(before + 1, view.games.rows().size());
  }

  @Test
  void aGameDatedYearsAheadIsNotTheNewestButHasNoDay() {
    in(1, 1, "me", "Lee");
    add(2, "2035-03-04", "me", "Kim", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    assertEquals(2, view.games.rows().size());
    assertNull(view.games.rows().get(1).day(), "the page asks for it");
    assertEquals(2, view.progress.games().size());
    List<LocalDate> days =
        view.progress.games().stream().map(g -> g.day()).filter(d -> d != null).toList();
    assertEquals(List.of(LocalDate.of(2026, 12, 2)), days);
  }

  // ---- games come in

  @Test
  void aFolderAndAnArchiveKeepTheirNamesAndLooseFilesGoToTheirs() throws IOException {
    Path folder = Files.createDirectory(dir.resolve("Cup 2024"));
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings = () -> add(games.size() + 1, "2026-12-01", "me", "Lee", "a.sgf", "");
    feed.bring(
        List.of(folder, dir.resolve("old.ZIP"), dir.resolve("a.sgf"), dir.resolve("b.sgf")),
        "My games");
    assertEquals(List.of("Cup 2024", "old", "My games"), library.collections);
    assertEquals(3, view.games.arrival().added());
    assertEquals(3, view.progress.games().size(), "graded at once");
    assertEquals(End.ADDED, view.last().end());
    assertEquals(3, view.last().done());
  }

  @Test
  void onlyWhatCameIsGradedAndTheRestWaitsForAnUpdate() {
    for (int id = 1; id <= 4; id++) add(id, "2026-12-0" + id, "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings = () -> add(9, "2026-12-20", "me", "Park", "b.sgf", "");
    feed.take("(;)", "Pasted game", "My games");
    assertEquals(List.of(9), view.progress.games().stream().map(MyGame::id).toList());
    assertEquals(5, view.games.rows().size());
    assertEquals(1, view.games.rows().stream().filter(ProgressGames.Row::graded).count());
    feed.update();
    assertEquals(5, view.progress.games().size());
  }

  @Test
  void newFoxGamesComeInByThemselvesWithoutTouchingTheOldOnes() {
    add(1, "2026-12-01", "me", "Lee", "fox:me:1", "");
    add(2, "2026-12-05", "Lee", "me", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings = () -> add(3, "2026-12-20", "me", "Park", "fox:me:3", "");
    feed.look();
    assertEquals(List.of("me"), library.asked);
    assertEquals(List.of(3), view.progress.games().stream().map(MyGame::id).toList());
    assertEquals("1", view.last().detail());
    assertFalse(view.games.arrival().undo(), "it would only come back");

    library.brings = () -> {};
    library.unreachable = true;
    view.statuses.clear();
    feed.look();
    assertEquals(End.NONE, view.last().end(), "nobody asked, so nobody hears of trouble");
  }

  @Test
  void whatCameByMistakeIsTakenOutAgain() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    library.brings =
        () -> {
          add(2, "2026-12-23", "me", "Park", "b.sgf", "");
          add(3, "2026-12-23", "me", "Park", "b.sgf", "");
        };
    feed.bring(List.of(dir), "My games");
    assertTrue(view.progress.ledger().points() > 0);
    feed.undo();
    assertEquals(List.of(1), games.stream().map(OpeningDatabase.GameRef::id).toList());
    assertNull(view.games.arrival());
    assertEquals(0, view.progress.ledger().points(), "their points go with them");
    feed.undo();
    assertEquals(1, games.size(), "once");
  }

  @Test
  void anOldGameWithTodaysDateEarnsNothingOnceItsDateIsRight() {
    add(1, "2026-12-23", "me", "Lee", "a.sgf", "");
    add(2, "2026-12-23", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    long both = view.progress.ledger().points();
    feed.date(1, LocalDate.of(2019, 5, 4));
    long one = view.progress.ledger().points();
    assertTrue(one > 0 && one < both, one + " of " + both);
    assertEquals(LocalDate.of(2019, 5, 4), view.progress.games().get(0).day());

    feed.date(1, TODAY);
    assertEquals(both, view.progress.ledger().points(), "and again when it was today after all");
  }

  @Test
  void aGameWithoutADateCountsForTheLevelOnlyUntilItHasOne() {
    add(1, "", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    assertEquals(1, view.games.undated());
    assertTrue(view.progress == null || view.progress.ledger().points() == 0);
    feed.date(1, TODAY);
    assertEquals(0, view.games.undated());
    assertTrue(view.progress.ledger().points() >= 300);
  }

  @Test
  void aGameThatNamesNobodyAsksWhichSideWasTheirs() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings =
        () -> {
          add(2, "2026-12-02", "", "", "app/2.sgf", "");
          add(3, "2026-12-03", "", "Kim", "app/3.sgf", "");
        };
    feed.bring(List.of(dir), "My games");
    assertEquals(List.of(3, 2), asked());
    assertEquals(1, view.games.rows().size(), "it is not known as theirs yet");
    feed.side(3, true);
    assertEquals(List.of(2), asked());
    assertEquals("me", games.get(0).metadata().blackPlayer());
    assertTrue(view.games.rows().get(0).graded(), "it is graded as soon as it is theirs");
    assertEquals(2, view.games.rows().size());
    assertEquals(2, view.games.arrival().games().size(), "what came in stays in view");

    feed.side(3, false);
    assertEquals("", games.get(0).metadata().blackPlayer(), "a wrong answer can be put right");
    assertEquals("me", games.get(0).metadata().whitePlayer());
  }

  private List<Integer> asked() {
    return view.games.arrival().games().stream()
        .filter(ProgressGames.Row::asks)
        .map(ProgressGames.Row::id)
        .toList();
  }

  @Test
  void anotherNameOfThePlayerIsAskedForOnceAndRemembered() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings =
        () -> {
          add(2, "2026-12-02", "Stone77", "Kim", "b.sgf", "");
          add(3, "2026-12-03", "Park", "Stone77", "b.sgf", "");
          add(4, "2026-12-04", "", "", "c.sgf", "");
        };
    feed.bring(List.of(dir), "My games");
    assertEquals(List.of("Stone77", "Kim", "Park"), view.games.arrival().names());
    feed.side(4, true);
    assertEquals(3, view.games.arrival().names().size(), "that says nothing about the names");
    feed.alsoMe("Stone77");
    assertEquals(List.of(), view.games.arrival().names());
    assertEquals(4, view.games.rows().size());
    assertEquals(3, view.progress.games().size());

    feed().open("me");
    assertEquals(4, view.games.rows().size(), "it is written down");
  }

  @Test
  void aNameThatIsThePlayersBringsTheOlderGamesUnderItAlongAndSaysSo() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    add(2, "2020-05-06", "Stone77", "Kim", "old.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings = () -> add(3, "2026-12-23", "Stone77", "Park", "b.sgf", "");
    feed.bring(List.of(dir), "My games");
    assertEquals(0, view.games.arrival().older());
    feed.alsoMe("Stone77");
    assertEquals(1, view.games.arrival().older());
    assertEquals(3, view.games.rows().size());

    feed.undo();
    assertEquals(List.of(1), view.games.rows().stream().map(ProgressGames.Row::id).toList());
    assertEquals(2, games.size(), "the older one stays, but it is Stone77's again");
    assertEquals("", PlayerNames.read(dir));
  }

  @Test
  void aWrongFoxNameIsTakenBackWithWhatItsGamesEarned() {
    add(1, "2026-12-23", "me", "Lee", "fox:me:1", "");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    long own = view.progress.ledger().points();
    library.brings = () -> add(2, "2026-12-23", "stranger", "Park", "fox:stranger:2", "");
    feed.account("stranger");
    assertTrue(view.progress.ledger().points() > own);
    assertEquals(
        List.of(
            new ProgressGames.Account("stranger", true), new ProgressGames.Account("me", false)),
        view.games.accounts());
    feed.notMe("stranger");
    assertEquals(List.of(new ProgressGames.Account("me", false)), view.games.accounts());
    assertEquals(1, view.games.rows().size());
    assertEquals(own, view.progress.ledger().points());
    assertEquals(2, games.size(), "the game stays in the library");
  }

  @Test
  void noneOfTheNamesIsAnAnswer() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings = () -> add(2, "2026-12-02", "Shin", "Kim", "b.sgf", "");
    feed.bring(List.of(dir), "My games");
    assertEquals(2, view.games.arrival().names().size());
    feed.noneOfThem();
    assertEquals(List.of(), view.games.arrival().names());
  }

  @Test
  void aSecondFoxNameBringsItsGamesInAsThePlayers() {
    add(1, "2026-12-01", "me", "Lee", "fox:me:1", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings = () -> add(2, "2026-12-20", "me too", "Park", "fox:me too:2", "");
    feed.account("me too");
    assertEquals(
        List.of("me too", "me"),
        view.games.accounts().stream().map(ProgressGames.Account::name).toList());
    assertEquals(2, view.games.rows().size());
    library.brings = () -> {};
    feed.account("nobody here");
    assertEquals(End.NOBODY, view.last().end());
    assertEquals(2, view.games.accounts().size());
  }

  @Test
  void aWatchedFolderBringsOnlyWhatIsNewInIt() throws IOException {
    Path folder = Files.createDirectory(dir.resolve("Sabaki"));
    Path old = Files.writeString(folder.resolve("old.sgf"), "(;)");
    now = 1_800_000_000_000L;
    Files.setLastModifiedTime(old, FileTime.fromMillis(now - 1000));
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings = () -> add(1, "2026-12-01", "me", "Lee", "Sabaki/old.sgf", "");
    feed.watch(folder);
    assertEquals(List.of("Sabaki"), library.collections);
    assertEquals(1, view.games.folders().size());

    now += 60_000;
    library.brings = () -> add(2, "2026-12-20", "me", "Kim", "Sabaki/new.sgf", "");
    feed.look();
    assertEquals(1, library.collections.size(), "nothing new, nothing read");
    Path fresh = Files.writeString(folder.resolve("new.sgf"), "(;)");
    Files.setLastModifiedTime(fresh, FileTime.fromMillis(now + 1000));
    now += 60_000;
    feed.look();
    assertEquals(List.of("Sabaki", "Sabaki"), library.collections);
    assertEquals(2, view.games.rows().size());

    feed.unwatch(folder);
    assertEquals(0, view.games.folders().size());
    feed.watch(Files.createDirectory(dir.resolve("empty")));
    assertEquals(2, library.collections.size(), "nothing to take in yet");
    assertEquals(1, view.games.folders().size());
  }

  @Test
  void aStopLeavesTheRestOfAWatchedFolderForTheNextTime() throws IOException {
    Path folder = Files.createDirectory(dir.resolve("Sabaki"));
    Path file = Files.writeString(folder.resolve("a.sgf"), "(;)");
    now = 1_800_000_000_000L;
    Files.setLastModifiedTime(file, FileTime.fromMillis(now - 1000));
    ProgressFeed feed = feed();
    feed.open("me");
    library.cut = true;
    feed.watch(folder);
    assertEquals(1, view.games.folders().size());
    now += 60_000;
    feed.look();
    assertEquals(2, library.collections.size(), "it was not through with it");
    library.cut = false;
    now += 60_000;
    feed.look();
    assertEquals(3, library.collections.size());
    now += 60_000;
    feed.look();
    assertEquals(3, library.collections.size(), "now it is");

    Path more = Files.writeString(folder.resolve("b.sgf"), "(;)");
    Files.setLastModifiedTime(more, FileTime.fromMillis(now + 1000));
    now += 60_000;
    library.cut = true;
    feed.look();
    library.cut = false;
    now += 60_000;
    feed.look();
    assertEquals(5, library.collections.size());
  }

  @Test
  void whatCameForOnePlayerIsNoNewsToAnother() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings = () -> add(2, "2026-12-20", "me", "Park", "b.sgf", "");
    feed.bring(List.of(dir), "My games");
    assertEquals(1, view.games.arrival().added());
    feed.pick("Lee");
    assertNull(view.games.arrival());
    feed.undo();
    assertEquals(2, games.size());
  }

  @Test
  void whatCameBeforeSayingWhoOneIsStaysInView() {
    ProgressFeed feed = feed();
    feed.open("");
    library.brings = () -> add(2, "2026-12-20", "me", "Park", "b.sgf", "");
    feed.bring(List.of(dir), "My games");
    feed.pick("me");
    assertEquals(1, view.games.arrival().added());
  }

  @Test
  void aNameFromSomebodysKifusIsNoFoxAccount() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.unreachable = true;
    feed.account("Lee");
    assertEquals(End.NO_FOX, view.last().end());
    assertEquals("", PlayerNames.read(dir), "it could not be taken back");
    library.unreachable = false;
    feed.account("Lee");
    assertEquals(End.NOBODY, view.last().end());
    assertEquals("", PlayerNames.read(dir));
  }

  @Test
  void stopWhileReadingAlsoStopsWhatWouldFollowByItself() {
    add(1, "2026-12-01", "me", "Lee", "fox:me:1", "");
    Deque<Runnable> jobs = new ArrayDeque<>();
    worker = jobs::add;
    ProgressFeed feed = feed();
    feed.open("me");
    feed.look();
    feed.stop();
    while (!jobs.isEmpty()) jobs.poll().run();
    assertNull(library.asked);
    feed.look();
    while (!jobs.isEmpty()) jobs.poll().run();
    assertEquals(List.of("me"), library.asked);
  }

  @Test
  void aWrongColourDoesNotCostTheOpponentTheirName() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    library.brings = () -> add(2, "2026-12-03", "", "Bob", "app/2.sgf", "");
    feed.bring(List.of(dir), "My games");
    feed.side(2, false);
    feed.side(2, true);
    assertEquals("me", games.get(0).metadata().blackPlayer());
    assertEquals("Bob", games.get(0).metadata().whitePlayer());
  }

  @Test
  void gradesMadeInTheBackgroundShowInAnOpenWindow() throws IOException {
    store = RatingStore.open(dir.resolve(RatingEngine.FOLDER));
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    assertEquals(1, view.waiting);
    GameRating.Side side = new GameRating.Side(3, 50, 0.4, 0.7, 1.5, 0.05);
    store.add(
        new GameRating(RatingStore.digest(records.get(1)), 101, 101, 64, "net", side, side, null));
    feed.refresh();
    assertEquals(1, view.progress.games().size());
  }

  @Test
  void gradesMadeElsewhereShowWithoutAWord() {
    add(1, "2026-12-01", "me", "Lee", "a.sgf", "");
    ProgressFeed feed = feed();
    feed.open("me");
    view.statuses.clear();
    RatingStore.open(dir.resolve(RatingEngine.FOLDER));
    feed.refresh();
    assertTrue(view.statuses.isEmpty());
    assertEquals(1, view.waiting);
  }

  @Test
  void aLongGradingMakesRoomForWhatIsDroppedAndGoesOn() {
    for (int id = 1; id <= 6; id++) add(id, "2026-12-0" + id, "me", "Lee", "a.sgf", "");
    Deque<Runnable> jobs = new ArrayDeque<>();
    worker = jobs::add;
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    List<Integer> order = new ArrayList<>();
    Path books = dir.resolve(Progress.FOLDER).resolve("books");
    library.brings = () -> add(9, "2026-12-20", "me", "Park", "b.sgf", "");
    view.onStatus =
        () -> {
          if (view.last().work() == Work.GRADING && view.last().done() == 2 && order.isEmpty()) {
            order.add(view.progress == null ? 0 : view.progress.games().size());
            feed.bring(List.of(dir), "My games");
          }
          if (view.last().end() == End.ADDED) {
            order.add(view.progress.games().size());
            assertFalse(Files.exists(books), "half of the games say nothing for the book yet");
          }
        };
    while (!jobs.isEmpty()) jobs.poll().run();
    assertTrue(Files.exists(books));
    assertEquals(3, order.get(1), "two of the old ones, then what was dropped");
    assertEquals(7, view.progress.games().size(), "and the rest after it");
    assertEquals(End.NEW_GAMES, view.last().end());
  }

  /** Runs what is asked for while the second of six games is graded; the games graded by then. */
  private int whileGrading(java.util.function.Consumer<ProgressFeed> asks, Runnable then) {
    for (int id = 1; id <= 6; id++) add(id, "2026-12-0" + id, "me", "Lee", "a.sgf", "");
    kifus.put(1, Set.of(1, 2));
    Deque<Runnable> jobs = new ArrayDeque<>();
    worker = jobs::add;
    ProgressFeed feed = feed();
    feed.open("me");
    feed.update();
    int[] graded = {0};
    view.onStatus =
        () -> {
          boolean grading = view.last().work() == Work.GRADING;
          if (grading && view.last().done() == 2 && graded[0] == 0) {
            graded[0] = -1;
            asks.accept(feed);
          }
          if (graded[0] == -1 && grading && view.last().done() > 2) {
            graded[0] = view.last().done();
            then.run();
          }
        };
    while (!jobs.isEmpty()) jobs.poll().run();
    assertEquals(6, view.progress.games().size(), "the grading goes on afterwards");
    return graded[0];
  }

  @Test
  void theListOfPlayersFollowsWhileGamesAreGraded() {
    whileGrading(
        f -> {
          f.tick(Set.of(1));
          f.depth(3);
        },
        () -> {
          assertEquals(Set.of(1), view.people.ticked());
          assertEquals(3, view.people.depth());
        });
  }

  @Test
  void namesAndPlatesDoNotWaitForTheEndOfAGrading() {
    add(20, "2025-12-01", "Ann", "Bob", "b.sgf", "");
    whileGrading(
        f -> {
          f.join("Ann", "Lee");
          f.hang(List.of("Bob"));
        },
        () -> {
          assertTrue(view.people.all().stream().noneMatch(p -> p.name().equals("Lee")));
          assertEquals(Set.of("bob"), view.people.hung());
        });
  }

  @Test
  void aTickWhileRivalsAreGradedWritesNoHalfDoneBook() {
    for (int id = 20; id <= 22; id++) add(id, "2025-12-0" + (id - 19), "Ann", "Bob", "b.sgf", "");
    Path books = dir.resolve(Progress.FOLDER).resolve("books");
    boolean[] ticked = {false};
    boolean[] hung = {false};
    whileGrading(
        f -> {
          f.hang(List.of("Bob"));
          Runnable before = view.onStatus;
          view.onStatus =
              () -> {
                before.run();
                if (view.last().work() == Work.GRADING && view.last().total() == 3 && !ticked[0]) {
                  ticked[0] = true;
                  f.tick(Set.of(1));
                }
                if (view.last().end() == End.HUNG) {
                  hung[0] = true;
                  assertFalse(Files.exists(books), "half of the games say nothing for the book");
                }
              };
        },
        () -> {});
    assertTrue(ticked[0] && hung[0]);
    assertTrue(Files.exists(books));
  }

  @Test
  void aNewPlayerFromFoxEndsTheGradingOfTheOldOne() {
    for (int id = 1; id <= 6; id++) add(id, "2026-12-0" + id, "me", "Lee", "a.sgf", "");
    Deque<Runnable> jobs = new ArrayDeque<>();
    worker = jobs::add;
    library.brings = () -> add(9, "2026-12-20", "Kim", "Park", "fox:Kim:9", "");
    ProgressFeed feed = feed();
    feed.open("me");
    feed.gradePlayer("me");
    boolean[] once = {false};
    view.onStatus =
        () -> {
          if (view.last().done() != 2 || once[0]) return;
          once[0] = true;
          feed.fetchPlayer("Kim");
        };
    while (!jobs.isEmpty()) jobs.poll().run();
    assertEquals("Kim", view.player);
    assertEquals(1, view.progress.games().size());
    assertTrue(view.people.waiting() >= 3, "the others' games wait");
  }
}
