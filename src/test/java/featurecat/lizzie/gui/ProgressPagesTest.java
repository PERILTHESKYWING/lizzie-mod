package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.progress.Games;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Training;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import java.awt.Point;
import java.awt.geom.Rectangle2D;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.RepaintManager;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The pages of the progress window under the mouse. */
class ProgressPagesTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  @TempDir Path dir;

  private final List<String> asked = new ArrayList<>();

  private final ProgressPage.Host host =
      new ProgressPage.Host() {
        private final ProgressSeen seen = ProgressSeen.nowhere();

        @Override
        public ProgressTexts texts() {
          return ProgressPagesTest.texts("en-US");
        }

        @Override
        public void openGame(int gameId) {
          asked.add("game " + gameId);
        }

        @Override
        public void moves(int gameId, Consumer<featurecat.lizzie.rating.KifuGame> then) {
          then.accept(
              featurecat.lizzie.rating.KifuGame.parse(
                  FakeKataGo.game(120, "me", "Lee", "B+R", "")));
        }

        @Override
        public void knock() {}

        @Override
        public ProgressSeen seen() {
          return seen;
        }

        @Override
        public void train() {}

        @Override
        public void player(String id) {
          asked.add("player " + id);
        }

        @Override
        public void addPlayers() {}
      };

  private static ProgressTexts texts(String language) {
    return new ProgressTexts(
        ResourceBundle.getBundle("l10n.DisplayStrings", Locale.forLanguageTag(language)));
  }

  private static PlayerRatings.Game game(int id, LocalDate day, String other) {
    boolean black = id % 2 == 0;
    return Games.game(
        id, day, black ? "me" : other, black ? other : "me", 3, 3, id % 3 == 0 ? "B+R" : "W+R");
  }

  private Progress progress(List<PlayerRatings.Game> games) {
    return new Progress.Library(games, PlayerDirectory.of(List.of(), List.of()))
        .of("me", TODAY, dir.resolve("progress"), Training.Log.NONE, true);
  }

  private static void onEvents(Runnable work) throws Exception {
    SwingUtilities.invokeAndWait(work);
  }

  /** Clicks on words of a page as they stand on it. */
  private static void press(ProgressPage page, String words) {
    TextProbe seen = new TextProbe();
    page.paint(seen);
    Rectangle2D at =
        seen.texts.stream()
            .filter(t -> t.words().equals(words))
            .findFirst()
            .orElseThrow(() -> new AssertionError(words + " is not on the page"))
            .area();
    page.click(new Point((int) at.getCenterX(), (int) at.getCenterY()), 1);
  }

  /** The button to the month before: it stands behind the year. */
  private static Point before(ProgressPage page) {
    TextProbe seen = new TextProbe();
    page.paint(seen);
    Rectangle2D year =
        seen.texts.stream().filter(t -> t.words().equals("2026")).findFirst().orElseThrow().area();
    return new Point((int) year.getMaxX() + 36, 80);
  }

  /** Whether a component asks for a new layout while something is done. */
  private static boolean laidOutAgain(JComponent of, Runnable work) {
    RepaintManager before = RepaintManager.currentManager(of);
    boolean[] asked = {false};
    RepaintManager.setCurrentManager(
        new RepaintManager() {
          @Override
          public void addInvalidComponent(JComponent c) {
            asked[0] |= c == of;
          }
        });
    try {
      work.run();
    } finally {
      RepaintManager.setCurrentManager(before);
    }
    return asked[0];
  }

  private static <P extends ProgressPage> P placed(P page, int width) {
    new JPanel(null).add(page);
    page.setSize(width, page.heightFor(width));
    page.doLayout();
    return page;
  }

  @Test
  void theOverviewHasRoomForTheGamesOfALongerTime() throws Exception {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 20; i++) games.add(game(i + 1, TODAY.minusDays(400 - i), "Lee"));
    for (int i = 20; i < 23; i++) games.add(game(i + 1, TODAY.minusDays(30 - i), "Lee"));
    Progress p = progress(games);
    onEvents(
        () -> {
          ProgressLevelPage page = new ProgressLevelPage(host, place -> {});
          page.show(p);
          placed(page, 924);
          int three = page.heightFor(924);
          assertTrue(laidOutAgain(page, () -> press(page, "All")));
          assertTrue(page.heightFor(924) > three);
          page.leave();
        });
  }

  /** The players page with two collections; what it asks for is noted. */
  private ProgressPlayersPage players(List<PlayerRatings.Game> games) {
    PlayerRatings.Table table =
        new Progress.Library(games, PlayerDirectory.of(List.of(), List.of())).table();
    List<ProgressPeople.Person> all = new ArrayList<>();
    for (PlayerRatings.Player p : table.players()) {
      all.add(new ProgressPeople.Person(p.id(), p.name(), p.games().size(), 0, p));
    }
    ProgressPlayersPage.Desk desk =
        (ProgressPlayersPage.Desk)
            Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {ProgressPlayersPage.Desk.class},
                (proxy, method, args) -> {
                  asked.add(method.getName() + (args == null ? "" : " " + args[0]));
                  return null;
                });
    ProgressPlayersPage page = new ProgressPlayersPage(host, desk);
    page.people(
        new ProgressPeople(
            all,
            List.of(
                new OpeningDatabase.Collection(1, "Cup", 5),
                new OpeningDatabase.Collection(2, "Club", 7)),
            Set.of(),
            0,
            0,
            games.size(),
            games.size(),
            0,
            0,
            0,
            "me",
            Set.of(),
            Map.of()));
    return placed(page, 924);
  }

  private List<PlayerRatings.Game> some() {
    List<PlayerRatings.Game> games = new ArrayList<>();
    String[] others = {"Zed", "Zed", "Ann", "Zed", "Kim"};
    for (int i = 0; i < 15; i++) games.add(game(i + 1, TODAY.minusDays(20 - i), others[i % 5]));
    return games;
  }

  @Test
  void collectionsTickedOneAfterAnotherAllCount() throws Exception {
    onEvents(
        () -> {
          ProgressPlayersPage page = players(some());
          press(page, "Cup  5");
          press(page, "Club  7"); // the figures for the first are not there yet
          assertEquals(List.of("tick [1]", "tick [1, 2]"), asked);
        });
  }

  @Test
  void theListOfPlayersIsPutInOrderAtOnce() throws Exception {
    onEvents(
        () -> {
          ProgressPlayersPage page = players(some());
          assertEquals("me", page.found().get(0).name());
          press(page, "Name");
          assertEquals("Ann", page.found().get(0).name());
          assertEquals(List.of("sort NAME"), asked);
        });
  }

  @Test
  void aMonthOfManyGamesHasRoomForAllThatIsSaidAboutIt() throws Exception {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 3; i++) games.add(game(i + 1, TODAY.minusDays(40), "Lee"));
    for (int i = 3; i < 400; i++) games.add(game(i + 1, TODAY.minusDays(20 - i % 20), "Lee"));
    Progress p = progress(games);
    onEvents(
        () -> {
          ProgressMonthPage page = new ProgressMonthPage(host, (month, board) -> {});
          page.show(p);
          placed(page, 924);
          int many = page.getHeight();
          TextProbe seen = new TextProbe();
          page.paint(seen);
          for (TextProbe.Text t : seen.texts) {
            assertTrue(t.area().getMaxY() < many, t.words() + " is below the page");
          }
          assertTrue(laidOutAgain(page, () -> page.click(before(page), 1)));
          assertTrue(page.heightFor(924) < many, "three games need less");
        });
  }
}
