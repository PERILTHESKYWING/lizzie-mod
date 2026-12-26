package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.gui.OpponentScout.Doing;
import featurecat.lizzie.progress.OpponentLog;
import featurecat.lizzie.progress.Opponents;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.GameEngine;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.RatingStore;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OpponentScoutTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

  @TempDir Path dir;

  private final Map<Integer, String> records = new HashMap<>();
  private final List<OpeningDatabase.GameRef> games = new ArrayList<>();
  private final List<String> asked = new ArrayList<>();
  private final Set<String> silent = new HashSet<>();
  private final Set<String> without = new HashSet<>();
  private final Set<String> unknown = new HashSet<>();
  private final List<OpponentScout.State> said = new ArrayList<>();
  private int news;
  private int engines;
  private long now = 1_000_000;
  private Runnable onStart = () -> {};
  private String broken;
  private RatingStore store;
  private OpponentLog log;

  @BeforeEach
  void open() {
    store = RatingStore.open(dir.resolve("ratings"));
    log = OpponentLog.open(dir);
  }

  private final ProgressFeed.Source source =
      new ProgressFeed.Source() {
        @Override
        public Path folder() {
          return dir;
        }

        @Override
        public List<OpeningDatabase.Collection> collections() {
          return List.of();
        }

        @Override
        public List<OpeningDatabase.GameRef> games(Set<Integer> collections) {
          return List.copyOf(games);
        }

        @Override
        public ProgressFeed.Fetch add(
            List<Path> files, String collection, OpeningImporter.Progress progress) {
          throw new AssertionError();
        }

        @Override
        public ProgressFeed.Fetch take(String record, String label, String collection) {
          throw new AssertionError();
        }

        @Override
        public void describe(int id, GameMetadata metadata) {
          throw new AssertionError();
        }

        @Override
        public void remove(Set<Integer> ids) {
          throw new AssertionError();
        }

        @Override
        public String load(int id) {
          return records.get(id);
        }

        @Override
        public ProgressFeed.Fetch fetch(
            List<String> accounts, int most, LocalDate from, OpeningImporter.Progress progress) {
          assertEquals(1, accounts.size(), "one after the other");
          assertEquals(Opponents.ENOUGH, most);
          String name = accounts.get(0);
          asked.add(name);
          boolean dumb = silent.contains(name);
          boolean gone = unknown.contains(name);
          int came = dumb || gone || without.contains(name) ? 0 : most;
          for (int i = 0; i < came; i++) game(name, "stranger " + i, TODAY.minusDays(i));
          return new ProgressFeed.Fetch() {
            @Override
            public OpeningImporter.Report await() {
              return new OpeningImporter.Report(
                  1,
                  came,
                  0,
                  dumb || gone ? 1 : 0,
                  false,
                  gone ? List.of("fox:" + name + ": no Fox account with this name") : List.of(),
                  List.of());
            }

            @Override
            public void cancel() {}
          };
        }
      };

  private void game(String black, String white, LocalDate day) {
    int id = games.size() + 1;
    records.put(id, FakeKataGo.game(100 + id, black, white, "B+R", ""));
    games.add(
        new OpeningDatabase.GameRef(
            id,
            new GameMetadata(
                black,
                white,
                "",
                "",
                day.toString(),
                "",
                "",
                "",
                "B+R",
                19,
                19,
                "Chinese",
                7.5,
                0,
                "fox:" + black + ":" + id),
            true));
  }

  private OpponentScout scout() {
    return new OpponentScout(
        new OpponentScout.Desk(
            source,
            new ProgressFeed.Grading(
                () -> {
                  if (broken != null) throw new IOException(broken);
                  engines++;
                  onStart.run();
                  return new GameEngine(new FakeKataGo());
                },
                () -> "net",
                () -> store),
            () -> PlayerDirectory.of(List.of(), List.of()),
            () -> "me"),
        log,
        () -> TODAY,
        () -> now,
        new OpponentScout.Listener() {
          @Override
          public void state(OpponentScout.State state) {
            said.add(state);
          }

          @Override
          public void graded() {
            news++;
          }
        });
  }

  /** Steps until it wants to wait; returns for how long. */
  private long steps(OpponentScout scout) {
    for (int i = 0; i < 200; i++) {
      long wait = scout.step();
      if (wait > OpponentScout.POLITE_MILLIS) return wait;
      now += wait;
    }
    throw new AssertionError("it never rests: " + said);
  }

  private OpponentScout.State last() {
    return said.get(said.size() - 1);
  }

  @Test
  void nothingHappensUntilThePlayerWantsIt() {
    game("me", "Lee", TODAY);
    OpponentScout scout = scout();
    assertEquals(OpponentScout.FOREVER, steps(scout));
    assertEquals(Doing.OFF, last().doing());
    assertEquals(1, last().depth(), "Fast unless another depth is picked");
    assertEquals(List.of(), asked);
    assertEquals(0, engines);
  }

  @Test
  void theOpponentsGamesAreFetchedAndGraded() {
    game("me", "Lee", TODAY);
    game("Park", "me", TODAY.minusDays(1));
    game("me", "Lee", TODAY.minusDays(2));
    OpponentScout scout = scout();
    scout.on(true);
    now += OpponentScout.QUIET_MILLIS;
    assertEquals(OpponentScout.LATER_MILLIS, steps(scout));
    assertEquals(List.of("Lee", "Park"), asked);
    assertEquals(1, engines, "the engine starts once for all of them");
    assertEquals(new OpponentScout.State(true, 1, 2, 2, Doing.DONE, ""), last());
    assertTrue(news > 0);
    long graded =
        games.stream()
            .filter(g -> store.get(RatingStore.digest(records.get(g.id()))) != null)
            .count();
    assertEquals(2 * Opponents.ENOUGH, graded, "as many of each");
    assertEquals(64, store.get(RatingStore.digest(records.get(4))).visits());

    asked.clear();
    steps(scout());
    assertEquals(List.of(), asked, "who is known is not asked about again");
  }

  @Test
  void itWaitsUntilTheComputerWasFreeForAMinute() {
    game("me", "Lee", TODAY);
    OpponentScout scout = scout();
    scout.on(true);
    assertEquals(OpponentScout.QUIET_MILLIS, steps(scout));
    assertEquals(Doing.WAITING, last().doing());
    scout.hold(true);
    now += 10 * OpponentScout.QUIET_MILLIS;
    assertEquals(OpponentScout.FOREVER, steps(scout));
    scout.hold(false);
    assertEquals(OpponentScout.QUIET_MILLIS, steps(scout));
    assertEquals(0, engines);
    now += OpponentScout.QUIET_MILLIS;
    steps(scout);
    assertEquals(1, engines);
  }

  @Test
  void theEngineGoesWhenSomethingElseNeedsIt() {
    game("me", "Lee", TODAY);
    OpponentScout scout = scout();
    scout.on(true);
    now += OpponentScout.QUIET_MILLIS;
    onStart = () -> scout.hold(true);
    assertEquals(OpponentScout.FOREVER, steps(scout));
    assertEquals(Doing.WAITING, last().doing());
    assertEquals(0, last().known());

    onStart = () -> {};
    scout.hold(false);
    now += OpponentScout.QUIET_MILLIS;
    steps(scout);
    assertEquals(2, engines);
    assertEquals(1, last().known(), "it goes on where it stopped");
    assertEquals(List.of("Lee"), asked);
  }

  @Test
  void whenFoxIsAwayItStopsAsking() {
    for (int i = 0; i < 6; i++) {
      game("me", "away " + i, TODAY.minusDays(i));
      silent.add("away " + i);
    }
    OpponentScout scout = scout();
    scout.on(true);
    now += OpponentScout.QUIET_MILLIS;
    assertEquals(OpponentScout.TROUBLE_MILLIS, steps(scout));
    assertEquals(Doing.NO_FOX, last().doing());
    assertEquals(OpponentScout.NO_ANSWERS, asked.size());
    silent.clear();
    steps(scout);
    assertEquals(Doing.DONE, last().doing());
    assertEquals(6, last().known(), "nobody was given up");
  }

  @Test
  void accountsThatAreGoneDoNotHoldUpTheOthers() {
    for (int i = 0; i < 4; i++) {
      game("me", "gone" + i, TODAY.minusDays(i));
      unknown.add("gone" + i);
    }
    game("me", "Lee", TODAY.minusDays(9));
    OpponentScout scout = scout();
    scout.on(true);
    now += OpponentScout.QUIET_MILLIS;
    steps(scout);
    assertEquals(Doing.DONE, last().doing());
    assertEquals(List.of("gone0", "gone1", "gone2", "gone3", "Lee"), asked);
    assertEquals(TODAY, log.asked("gone0"), "and nobody asks about them again");
  }

  @Test
  void somebodyFoxDoesNotKnowIsAskedAboutOnce() {
    game("me", "renamed", TODAY);
    game("me", "Lee", TODAY.minusDays(1));
    game("me", "hides", TODAY.minusDays(2));
    silent.add("renamed");
    without.add("hides");
    OpponentScout scout = scout();
    scout.on(true);
    now += OpponentScout.QUIET_MILLIS;
    steps(scout);
    assertEquals(List.of("renamed", "Lee", "hides"), asked);
    steps(scout);
    assertEquals(3, asked.size());
    assertEquals(TODAY, log.asked("renamed"), "Fox answered about others, so it is not away");
  }

  @Test
  void aLastOneWhoIsNotThereIsLeftAlone() {
    game("me", "renamed", TODAY);
    silent.add("renamed");
    OpponentScout scout = scout();
    scout.on(true);
    now += OpponentScout.QUIET_MILLIS;
    assertEquals(OpponentScout.LATER_MILLIS, steps(scout));
    assertEquals(OpponentScout.LATER_MILLIS, steps(scout));
    assertEquals(1, asked.size());
  }

  @Test
  void anEngineThatDoesNotStartSaysWhyAndIsLeftForAWhile() {
    game("me", "Lee", TODAY);
    broken = "no engine";
    OpponentScout scout = scout();
    scout.on(true);
    now += OpponentScout.QUIET_MILLIS;
    assertEquals(OpponentScout.TROUBLE_MILLIS, steps(scout));
    assertEquals(Doing.FAILED, last().doing());
    assertEquals("no engine", last().detail());
  }

  @Test
  void withoutFoxGamesThereIsNothingToFind() {
    records.put(1, FakeKataGo.game(120, "me", "Lee", "B+R", ""));
    games.add(
        new OpeningDatabase.GameRef(
            1,
            new GameMetadata(
                "me", "Lee", "", "", "2026-12-20", "", "", "", "B+R", 19, 19, "", 7.5, 0, "a.sgf"),
            true));
    OpponentScout scout = scout();
    scout.on(true);
    steps(scout);
    assertEquals(Doing.NO_GAMES, last().doing());
    assertEquals(List.of(), asked);
  }

  @Test
  void turnedOffItLetsGoAtOnce() throws Exception {
    game("me", "Lee", TODAY);
    OpponentScout scout = scout();
    scout.on(true);
    now += OpponentScout.QUIET_MILLIS;
    onStart = () -> scout.on(false);
    assertEquals(OpponentScout.FOREVER, steps(scout));
    assertFalse(last().on());
    Thread thread = new Thread(scout);
    thread.start();
    scout.close();
    thread.join(5000);
    assertFalse(thread.isAlive());
  }
}
