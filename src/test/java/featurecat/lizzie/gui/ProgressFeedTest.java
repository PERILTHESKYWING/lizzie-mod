package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.gui.ProgressFeed.End;
import featurecat.lizzie.gui.ProgressFeed.Work;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.GameEngine;
import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.RatingRun;
import featurecat.lizzie.rating.RatingStore;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgressFeedTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  @TempDir Path dir;

  private final Map<Integer, String> records = new HashMap<>();
  private final List<OpeningDatabase.GameRef> games = new ArrayList<>();
  private final Heard view = new Heard();
  private final Library library = new Library();
  private long now;
  private long loadTakes;
  private RatingRun.EngineStarter engine = () -> new GameEngine(new FakeKataGo());

  /** What the window was told last. */
  private static final class Heard implements ProgressFeed.View {
    List<ProgressFeed.Name> names = List.of();
    String player;
    Progress progress;
    int waiting = -1;
    boolean nobody;
    int shown;
    final List<ProgressFeed.Status> statuses = new ArrayList<>();
    final List<Double> searched = java.util.Collections.synchronizedList(new ArrayList<>());
    Runnable onStatus = () -> {};

    @Override
    public void names(List<ProgressFeed.Name> n) {
      names = n;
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

    @Override
    public Path folder() {
      return dir;
    }

    @Override
    public List<OpeningDatabase.GameRef> games() {
      return List.copyOf(games);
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
      int before = games.size();
      if (!unreachable) brings.run();
      int added = games.size() - before;
      return new ProgressFeed.Fetch() {
        @Override
        public OpeningImporter.Report await() {
          return new OpeningImporter.Report(1, added, 0, unreachable ? 1 : 0, false, List.of());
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
        () -> PlayerDirectory.of(List.of(), List.of()),
        () -> new ProgressFeed.Grading(48, engine, () -> "net"),
        () -> TODAY,
        () -> now,
        Runnable::run,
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
    RatingStore.open(dir.resolve(PlayerStrengthWindow.FOLDER))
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
}
