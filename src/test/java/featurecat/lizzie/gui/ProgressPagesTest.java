package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.progress.Games;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Records;
import featurecat.lizzie.progress.Training;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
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

  /** Puts a page where it is showing, as in an open window. */
  private static <P extends ProgressPage> P open(P page, int width) {
    JPanel window =
        new JPanel(null) {
          @Override
          public boolean isShowing() {
            return true;
          }
        };
    placed(page, width);
    window.add(page);
    page.addNotify();
    assertTrue(page.isShowing());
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

  @Test
  void theBestWinLeavesTheAverageOfTheOpponentsReadable() throws Exception {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 12; i++) {
      games.add(
          game(i + 1, TODAY.minusDays(i), "Kobayashi Koichi honorary Kisei (Kansai Ki-in team)"));
    }
    Progress p = progress(games);
    onEvents(
        () -> {
          ProgressLevelPage page = new ProgressLevelPage(host, place -> {});
          page.show(p);
          placed(page, 704);
          TextProbe seen = new TextProbe();
          page.paint(seen);
          assertTrue(
              seen.texts.stream().anyMatch(t -> t.words().startsWith("Best win: Kobayashi")));
          assertEquals(List.of(), seen.clashes());
          page.leave();
        });
  }

  @Test
  void oneGameOnOneDayIsNotCountedAsMany() throws Exception {
    Progress p = progress(List.of(game(1, TODAY, "Lee")));
    onEvents(
        () -> {
          ProgressMonthPage month = new ProgressMonthPage(host, (shown, board) -> {});
          month.show(p);
          assertTrue(said(month).contains("Played or trained on 1 day"));
          ProgressGraphsPage graphs = new ProgressGraphsPage(host);
          graphs.show(p);
          assertTrue(said(graphs).contains("Averages over 1 game"));
          ProgressPlayersPage players = players(some());
          players.people(withoutRecord(people(some(), 0, Set.of()), 1));
          assertTrue(said(players).stream().anyMatch(t -> t.startsWith("1 game has no moves")));
          month.leave();
          graphs.leave();
        });
  }

  private static ProgressPeople withoutRecord(ProgressPeople p, int games) {
    return new ProgressPeople(
        p.all(),
        p.kifus(),
        p.ticked(),
        p.depth(),
        p.sort(),
        p.games(),
        p.graded(),
        p.waiting(),
        games,
        p.joined(),
        p.me(),
        p.hung(),
        p.tracks(),
        p.houses());
  }

  private static List<String> said(ProgressPage page) {
    page.setSize(924, page.heightFor(924));
    TextProbe seen = new TextProbe();
    page.paint(seen);
    return seen.texts.stream().map(TextProbe.Text::words).toList();
  }

  @Test
  void aTitlesShapeIsNotLaidAgainAtEveryGradedGame() throws Exception {
    Progress p = progress(some());
    onEvents(
        () -> {
          ProgressTitlesPage page = new ProgressTitlesPage(host);
          page.show(p);
          open(page, 924);
          page.enter();
          page.motion.finish();
          page.show(progress(some()));
          assertFalse(page.motion.isRunning(), "nothing changed");
          page.leave();
        });
  }

  @Test
  void aPlateHungOnTheWallFallsAllTheWay() throws Exception {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 12; i++) games.add(game(i + 1, TODAY.minusDays(i), "Lee"));
    Progress p = progress(List.of(game(1, TODAY, "Kim"))); // Lee hangs nowhere yet
    onEvents(
        () -> {
          ProgressPlayerPage page = new ProgressPlayerPage(host, desk(), () -> {});
          page.show(p);
          page.people(people(games, 0, Set.of()));
          page.look(PlayerDirectory.of(List.of(), List.of()).id("Lee"));
          open(page, 924);
          page.enter();
          page.motion.finish();
          Point plate = new Point(ProgressStyle.PAD + 80, 60);
          page.people(people(games, 0, Set.of(page.id())));
          page.show(p); // comes right after them
          assertTrue(page.motion.isRunning());
          page.paint(new TextProbe());
          page.click(plate, 1);
          assertEquals(List.of(), asked, "it is still falling");
          page.motion.finish();
          page.paint(new TextProbe());
          page.click(plate, 1);
          assertEquals(List.of("wall"), asked);
          page.leave();
        });
  }

  /** The players page with two collections; what it asks for is noted. */
  private ProgressPlayersPage players(List<PlayerRatings.Game> games) {
    return players(games, 0);
  }

  private ProgressPlayersPage players(List<PlayerRatings.Game> games, int ungraded) {
    ProgressPlayersPage page = new ProgressPlayersPage(host, desk());
    page.people(people(games, ungraded, Set.of()));
    return placed(page, 924);
  }

  private ProgressPlayersPage.Desk desk() {
    return (ProgressPlayersPage.Desk)
        Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class<?>[] {ProgressPlayersPage.Desk.class},
            (proxy, method, args) -> {
              asked.add(method.getName() + (args == null ? "" : " " + args[0]));
              return null;
            });
  }

  private static ProgressPeople people(
      List<PlayerRatings.Game> games, int ungraded, Set<String> hung) {
    Progress.Library library =
        new Progress.Library(games, PlayerDirectory.of(List.of(), List.of()));
    PlayerRatings.Table table = library.table();
    List<ProgressPeople.Person> all = new ArrayList<>();
    for (PlayerRatings.Player p : table.players()) {
      all.add(
          new ProgressPeople.Person(p.id(), p.name(), p.games().size() + ungraded, ungraded, p));
    }
    return new ProgressPeople(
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
        hung,
        library.tracks(),
        Houses.EMPTY);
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
  void theCourseOfALevelIsOnlyDrawnFromEnoughGradedGames() throws Exception {
    onEvents(
        () -> {
          // three of Ann's nine games are graded
          ProgressPlayersPage page = players(some(), 6);
          page.searchField().setText("Ann");
          assertFalse(blue(page), "no course from three games");
          page.searchField().setText("Zed");
          assertTrue(blue(page));
        });
  }

  private static boolean blue(ProgressPage page) {
    BufferedImage im =
        new BufferedImage(page.getWidth(), page.getHeight(), BufferedImage.TYPE_INT_RGB);
    page.paint(im.createGraphics());
    int below = ProgressPlayersPage.PAINTING + 200;
    for (int y = below; y < im.getHeight(); y++) {
      for (int x = 0; x < im.getWidth(); x++) {
        if (im.getRGB(x, y) == ProgressStyle.BLUE.getRGB()) return true;
      }
    }
    return false;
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

  @Test
  void theAchievementsOfAMonthAreNamedOnlyWhereTheyAre() throws Exception {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 12; i++) games.add(game(i + 1, TODAY.minusDays(12 - i), "Lee"));
    Games.since(dir.resolve("progress"), "me", TODAY.minusDays(20));
    Progress p = progress(games);
    onEvents(
        () -> {
          ProgressMonthPage page = new ProgressMonthPage(host, (month, board) -> {});
          page.show(p);
          placed(page, 924);
          page.paint(
              new BufferedImage(924, page.getHeight(), BufferedImage.TYPE_INT_RGB)
                  .createGraphics());
          Map<String, Rectangle> named = new HashMap<>();
          for (int y = 0; y < page.getHeight(); y += 4) {
            for (int x = 0; x < 924; x += 4) {
              page.point(new Point(x, y));
              if (page.getToolTipText() == null) continue;
              named.merge(page.getToolTipText(), new Rectangle(x, y, 1, 1), Rectangle::union);
            }
          }
          assertFalse(named.isEmpty());
          named.forEach((name, at) -> assertTrue(at.height <= 92, name + " is named at " + at));
        });
  }

  @Test
  void escapeTakesAwayWhatIsWrittenInTheSearchFirst() throws Exception {
    onEvents(
        () -> {
          JTextField search = players(some()).searchField();
          Object name = search.getInputMap().get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
          Action escape = search.getActionMap().get(name);
          assertFalse(escape.isEnabled(), "in an empty field the key is for the window");
          search.setText("zed");
          assertTrue(escape.isEnabled());
          escape.actionPerformed(null);
          assertEquals("", search.getText());
        });
  }

  @Test
  void theListOfNamesStaysWhereItIsWhenFiguresCome() throws Exception {
    List<ProgressFeed.Name> names = new ArrayList<>();
    for (int i = 0; i < 90; i++) names.add(new ProgressFeed.Name("p" + i, "P" + i, 90 - i));
    List<ProgressFeed.Name> more = new ArrayList<>(names);
    more.add(0, new ProgressFeed.Name("new", "New", 200));
    onEvents(
        () -> {
          ProgressStart start = new ProgressStart(texts("en-US"), n -> {}, n -> {});
          start.names(names);
          start.setSize(900, 700);
          start.doLayout();
          JViewport view =
              (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, start.shown());
          start.shown().setSelectedIndex(60);
          view.setViewPosition(new Point(0, 2900));
          start.names(more);
          assertEquals("P60", start.shown().getSelectedValue().name().name());
          assertEquals(new Point(0, 2900), view.getViewPosition());
          start.search().setText("P1");
          assertEquals(0, start.shown().getSelectedIndex(), "something else was written");
        });
  }

  @Test
  void achievementsThatComeDownAreNotCutOffByTheNextFigures() throws Exception {
    Games.since(dir.resolve("progress"), "me", TODAY.minusDays(60));
    Progress p = progress(some());
    host.seen().put("feats", "-");
    onEvents(
        () -> {
          ProgressFeatsPage page = new ProgressFeatsPage(host);
          page.show(p);
          int fresh = page.news();
          assertTrue(fresh > 0);
          page.enter();
          page.show(p);
          assertEquals(fresh, page.news());
          page.leave();
        });
  }

  /** A wall with this many others on it, the player below them. */
  private ProgressWallPage wall(double level, int others) {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < others * 3; i++) {
      String other = "Player" + (char) ('A' + i % others % 26) + i % others;
      double theirs = level + i % others * 0.02;
      games.add(Games.game(i + 1, TODAY.minusDays(i / 3), "me", other, level, theirs, "W+R"));
    }
    ProgressWallPage page = new ProgressWallPage(host);
    page.show(progress(games));
    return page;
  }

  @Test
  void theNamesOfLowGradesDoNotRunIntoEachOther() throws Exception {
    Progress p =
        new Progress.Library(
                List.of(
                    ranked(1, "25k", "25k"),
                    ranked(2, "25k", "24k"),
                    ranked(3, "25k", "25k"),
                    ranked(4, "25k", "24k")),
                PlayerDirectory.of(List.of(), List.of()))
            .of("me", TODAY, dir.resolve("progress"), Training.Log.NONE, true);
    assertTrue(p.level() < -18, "about 20 kyu: " + p.level());
    onEvents(
        () -> {
          ProgressWallPage page = new ProgressWallPage(host);
          page.show(p);
          placed(page, 924);
          TextProbe seen = new TextProbe();
          page.paint(seen);
          assertEquals(List.of(), seen.clashes());
        });
  }

  private static PlayerRatings.Game ranked(int id, String mine, String theirs) {
    return new PlayerRatings.Game(
        id,
        TODAY.minusDays(9 - id).toString(),
        "me",
        "Lee" + id % 2,
        mine,
        theirs,
        "B+R",
        false,
        Games.rating(-6, -6, null));
  }

  @Test
  void theWholePlateOfThePlayerTurnsOver() throws Exception {
    onEvents(
        () -> {
          ProgressWallPage page = placed(wall(3, 1), 924);
          Point foot = new Point((int) page.plate().getCenterX(), (int) page.plate().getMaxY() - 3);
          page.click(foot, 1);
          assertTrue(page.motion.isRunning());
          page.leave();
        });
  }

  @Test
  void theWallOpensWhereThePlayersPlateHangs() throws Exception {
    onEvents(
        () -> {
          ProgressWallPage page = wall(1.2, 60);
          JViewport window = new JViewport();
          window.setSize(1500, 500);
          window.setView(page);
          page.enter();
          Rectangle2D opened = page.plate();
          page.heightFor(1500);
          assertEquals(page.plate(), opened, "laid for the width the window has");
          page.leave();
        });
  }

  @Test
  void gamesAndWeeksOfOtherYearsSayWhich() throws Exception {
    List<PlayerRatings.Game> games = new ArrayList<>();
    games.add(game(1, LocalDate.of(2024, 3, 5), "Lee"));
    games.add(game(2, LocalDate.of(2026, 12, 20), "Lee"));
    Progress p = progress(games);
    Records.Line week = new Records.Line(1, LocalDate.of(2024, 3, 4), null, false);
    onEvents(
        () -> {
          ProgressLevelPage page = new ProgressLevelPage(host, place -> {});
          page.show(p);
          placed(page, 924);
          press(page, "All");
          page.leave();
          page.setSize(924, page.heightFor(924));
          TextProbe seen = new TextProbe();
          page.paint(seen);
          List<String> words = seen.texts.stream().map(TextProbe.Text::words).toList();
          assertTrue(words.contains("Mar 5, 2024"));
          assertTrue(words.contains("Dec 20"), "this year goes without saying");
          assertEquals(List.of(), seen.clashes());
          assertEquals(
              "Week of Mar 4, 2024",
              ProgressTitlesPage.name(host.texts(), Records.Span.WEEK, week, TODAY));
        });
  }
}
