package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.progress.Games;
import featurecat.lizzie.progress.Month;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.KifuGame;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.Unrated;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgressWindowTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  @TempDir Path dir;

  private final List<Integer> opened = new ArrayList<>();
  private int knocks;
  private String board = "";
  private boolean opponents;
  private int opponentsDepth = -1;
  private Progress.Library library;

  private final ProgressWindow.App app =
      new ProgressWindow.App() {
        @Override
        public void openGame(int gameId) {
          opened.add(gameId);
        }

        @Override
        public void record(int gameId, Consumer<String> then) {
          then.accept(FakeKataGo.game(120, "me", "Lee", "B+R", ""));
        }

        @Override
        public void knock() {
          knocks++;
        }

        @Override
        public void train() {}

        @Override
        public String names() {
          return "me = Me2";
        }

        @Override
        public String board() {
          return board;
        }

        @Override
        public void opponents(boolean on) {
          opponents = on;
        }

        @Override
        public void opponentsDepth(int depth) {
          opponentsDepth = depth;
        }
      };

  private Progress progress(int games) {
    return progress(games, 3);
  }

  private Progress progress(int games, double standard) {
    List<PlayerRatings.Game> all = new ArrayList<>();
    String[] others = {"Lee", "Park", "柯潔", "ヒカル"};
    for (int i = 0; i < games; i++) {
      String other = others[i % others.length];
      boolean black = i % 2 == 0;
      double level = standard + i * 0.01;
      LocalDate day = TODAY.minusDays(games - i);
      all.add(
          Games.game(
              i + 1,
              day,
              black ? "me" : other,
              black ? other : "me",
              black ? level : standard,
              black ? standard : level,
              i % 3 == 0 ? "B+R" : "W+3.5"));
    }
    library = new Progress.Library(all, PlayerDirectory.of(List.of(), List.of()));
    Path folder = dir.resolve("progress");
    Games.since(folder, "me", TODAY.minusDays(20));
    return library.of("me", TODAY, folder, Games.puzzles(TODAY.minusDays(12), 12, 12), true);
  }

  /** Everybody in the library of the last {@link #progress}, as the feed tells them. */
  private ProgressPeople people(Set<String> hung) {
    List<ProgressPeople.Person> all = new ArrayList<>();
    for (PlayerRatings.Player p : library.table().players()) {
      all.add(new ProgressPeople.Person(p.id(), p.name(), p.games().size() + 1, 1, p));
    }
    all.add(new ProgressPeople.Person("new", "Newcomer", 2, 2, null));
    return new ProgressPeople(
        all,
        List.of(
            new OpeningDatabase.Collection(1, "Fox games", 30),
            new OpeningDatabase.Collection(2, "A tournament with a long name of its own", 12)),
        Set.of(1),
        2,
        0,
        42,
        40,
        2,
        3,
        1,
        "me",
        hung,
        library.tracks(),
        SampleHouses.of(
            "me",
            -0.6,
            0.5,
            0.3,
            all.stream().map(ProgressPeople.Person::id).filter(id -> !id.equals("me")).toList()));
  }

  /** Games of every kind, with something left to ask when {@code nameless} says so. */
  private static ProgressGames games(boolean nameless) {
    List<ProgressGames.Row> rows = new ArrayList<>();
    String[] others = {"Lee", "\u67ef\u6f54", "A player with quite a long name of 9 words", ""};
    Unrated[] why = Unrated.values();
    for (int i = 0; i < 24; i++) {
      rows.add(
          new ProgressGames.Row(
              i + 1,
              i > 20 ? null : TODAY.minusDays(i),
              i % 2 == 0 ? 1 : -1,
              i % 2 == 0 ? "me" : others[i % 4],
              i % 2 == 0 ? others[i % 4] : "me",
              i % 3 == 0 ? "9 dan" : "",
              i % 3 - 1,
              "B+R",
              i % 2 == 0 ? "fox:me:" + i : "Cup 2024/round " + i + ".sgf",
              i < 9,
              i < 9 || i % 8 == 7 ? null : why[i % why.length]));
    }
    List<ProgressGames.Row> came = new ArrayList<>();
    String file = "Cup/2024-05-06 a long name of a file.sgf";
    for (int i = 0; i < (nameless ? 5 : 40); i++) {
      boolean mine = i % 3 == 0;
      came.add(
          new ProgressGames.Row(
              i + 100,
              i % 4 == 3 ? null : TODAY.minusDays(i),
              mine ? 1 : 0,
              mine ? "me" : i % 3 == 1 ? "" : "A player with quite a long name",
              i % 3 == 1 ? "" : "\u67ef\u6f54",
              mine ? "9 dan" : "",
              mine ? 1 : 0,
              i % 2 == 0 ? "B+R" : "W+12.5",
              i == 3 ? "fox:me:77" : file,
              false,
              null));
    }
    return new ProgressGames(
        rows,
        List.of(
            new ProgressGames.Account("me", false),
            new ProgressGames.Account(
                "\u6211\u7684\u5f88\u957f\u7684\u91ce\u72d0\u6635\u79f0 and a name longer than any"
                    + " line",
                true)),
        List.of(
            new ProgressGames.Folder(
                "sabaki", "Sabaki games of this year and all the last", false)),
        new ProgressGames.Arrival(
            1234,
            17,
            3,
            21,
            came,
            true,
            nameless
                ? List.of()
                : List.of("Kim", "\u67ef\u6f54", "Somebody with a longer name", "Lee")));
  }

  private static ScoutState scouting(ScoutState.Doing doing) {
    return new ScoutState(
        doing != ScoutState.Doing.OFF, 1, 118, 140, doing, "a very long Fox name");
  }

  private ProgressWindow window(String language) {
    return new ProgressWindow(
        app,
        new ProgressTexts(
            ResourceBundle.getBundle("l10n.DisplayStrings", Locale.forLanguageTag(language))),
        ProgressSeen.nowhere());
  }

  private static BufferedImage paint(Component c) {
    lay(c);
    lay(c);
    BufferedImage image =
        new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    c.paint(g);
    g.dispose();
    return image;
  }

  private static void lay(Component c) {
    if (!(c instanceof Container k)) return;
    k.doLayout();
    for (Component child : k.getComponents()) lay(child);
  }

  private static void onEvents(Runnable work) throws Exception {
    SwingUtilities.invokeAndWait(work);
  }

  @Test
  void everyPageDrawsInEveryLanguage() throws Exception {
    Progress p = progress(40);
    assertNotNull(p);
    onEvents(
        () -> {
          for (String language :
              List.of("en-US", "zh-CN", "zh-TW", "zh-HK", "ja-JP", "ko", "th-TH")) {
            ProgressWindow w = window(language);
            w.content().setSize(980, 600);
            w.people(people(Set.of("lee")));
            w.games(games(false));
            w.opponents(scouting(ScoutState.Doing.GRADING));
            w.progress("me", p);
            for (ProgressNav.Place place : ProgressNav.Place.values()) {
              w.go(place);
              assertEquals(place, w.place());
              paint(w.content());
              w.page().leave();
              paint(w.content());
            }
          }
        });
  }

  @Test
  void noTwoTextsTouchInAnyLanguageHoweverNarrowTheWindow() throws Exception {
    Progress p = progress(40);
    List<String> wrong = new ArrayList<>();
    onEvents(
        () -> {
          for (String language :
              List.of("en-US", "zh-CN", "zh-TW", "zh-HK", "ja-JP", "ko", "th-TH")) {
            ProgressWindow w = window(language);
            w.people(people(Set.of("lee")));
            w.progress("me", p);
            w.games(games(language.length() % 2 == 0));
            w.opponents(scouting(ScoutState.Doing.FETCHING));
            for (int width : new int[] {964, 980, 1100, 1200, 1900}) {
              for (int page = 0; page < ProgressNav.Place.values().length + 2; page++) {
                String place = turn(w, page);
                w.page().leave();
                TextProbe probe = new TextProbe();
                int wide = width - ProgressNav.WIDTH;
                w.page().paint(probe, wide, Math.max(600, w.page().heightFor(wide)));
                String where = language + " " + width + " " + place + ": ";
                for (String clash : probe.clashes()) wrong.add(where + clash);
                for (TextProbe.Text t : probe.texts) {
                  if (t.area().getMinX() < 0 || t.area().getMaxX() > wide) {
                    wrong.add(where + t.words() + " leaves the page");
                  }
                }
              }
            }
          }
        });
    assertEquals(List.of(), wrong);
  }

  /** Everything written on the page of a player. */
  private List<String> written(Progress p, String player) {
    ProgressWindow w = window("en-US");
    w.people(people(Set.of("lee")));
    w.progress("me", p);
    w.player(player);
    w.page().leave();
    TextProbe probe = new TextProbe();
    w.page().paint(probe, 924, w.page().heightFor(924));
    return probe.texts.stream().map(TextProbe.Text::words).toList();
  }

  @Test
  void aHandfulOfGamesSaysNothingAboutAUsualRange() throws Exception {
    Progress many = progress(64);
    onEvents(() -> assertTrue(written(many, "lee").contains("Usual range")));
    Progress few = progress(16);
    onEvents(() -> assertFalse(written(few, "lee").contains("Usual range"), "4 games"));
  }

  @Test
  void zhangqisGradeIsOnlyShownOfDanPlayers() throws Exception {
    Progress dan = progress(40);
    onEvents(() -> assertTrue(written(dan, "lee").contains("Zhangqi’s grade")));
    Progress kyu = progress(40, 1.2);
    onEvents(
        () -> {
          List<String> words = written(kyu, "lee");
          assertTrue(words.contains("10 games"), words.toString());
          assertFalse(words.contains("Zhangqi’s grade"), words.toString());
        });
  }

  /** Turns to a page, or to a player's own page: one with games and one without. */
  private static String turn(ProgressWindow w, int page) {
    ProgressNav.Place[] all = ProgressNav.Place.values();
    if (page < all.length) {
      w.go(all[page]);
      return all[page].name();
    }
    String id = page == all.length ? "lee" : "new";
    w.player(id);
    return "player " + id;
  }

  @Test
  void onlyTheFirstFiguresOpenTheOverviewLaterOnesLeaveTheReaderWhereTheyAre() throws Exception {
    Progress few = progress(5);
    Progress more = progress(9);
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.progress("me", few);
          assertEquals(ProgressNav.Place.OVERVIEW, w.place());
          w.go(ProgressNav.Place.GRAPHS);
          w.progress("me", more);
          assertEquals(ProgressNav.Place.GRAPHS, w.place());
          assertEquals(9, w.page().data.games().size());
          w.page().leave();
        });
  }

  @Test
  void anotherPlayerBeginsWithTheOverviewWhateverPageWasAskedForBefore() throws Exception {
    Progress p = progress(9);
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.progress("me", p);
          w.toFront(ProgressNav.Place.WALL);
          assertEquals(ProgressNav.Place.WALL, w.place());
          w.progress("Lee", p);
          assertEquals(ProgressNav.Place.OVERVIEW, w.place());
          w.page().leave();
        });
  }

  @Test
  void whoeverIsAskedWhoTheyAreGetsToThePageTheyWanted() throws Exception {
    Progress p = progress(9);
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.nobody();
          w.go(ProgressNav.Place.WALL);
          w.progress("me", p);
          assertEquals(ProgressNav.Place.WALL, w.place());
          w.go(ProgressNav.Place.GRAPHS);
          w.progress("Lee", p);
          assertEquals(ProgressNav.Place.OVERVIEW, w.place(), "it was asked for once only");
          w.page().leave();
        });
  }

  /** Whether the list on the left says that new achievements wait. */
  private static boolean newFeats(ProgressWindow w) {
    BufferedImage im = paint(w.content());
    int y = 118 + ProgressNav.Place.FEATS.ordinal() * 54 + 14;
    return im.getRGB(55, y) == ProgressStyle.GOLD.getRGB();
  }

  @Test
  void achievementsSeenAsTheyComeAreNotNewsAfterwards() throws Exception {
    Progress p = progress(9);
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.content().setSize(1200, 820);
          w.progress("me", p);
          assertFalse(newFeats(w));
          w.seen().put("feats", "-");
          w.progress("me", p);
          assertTrue(newFeats(w));
          w.go(ProgressNav.Place.FEATS);
          w.seen().put("feats", "-");
          w.page().leave();
          w.progress("me", p);
          w.go(ProgressNav.Place.GRAPHS);
          assertFalse(newFeats(w));
          w.page().leave();
        });
  }

  @Test
  void thePlayerIsRememberedOnceTheyHaveGames() throws Exception {
    Progress p = progress(5);
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.nobody();
          assertEquals("", w.seen().player());
          w.nothingGraded("me", 5);
          assertEquals("me", w.seen().player());
          w.content().setSize(980, 600);
          paint(w.content());
          w.progress("me", p);
          w.seen().put("level", 3.2);
          w.progress("me", p);
          assertEquals(3.2, w.seen().number("level", 0), "the same player keeps what they saw");
          w.page().leave();
        });
  }

  @Test
  void theMistClearsWhileTheFirstGameIsSearched() throws Exception {
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.nothingGraded("me", 5);
          w.status(
              new ProgressFeed.Status(ProgressFeed.Work.GRADING, 0, 5, ProgressFeed.End.NONE, ""));
          w.content().setSize(1200, 820);
          BufferedImage before = paint(w.content());
          w.searched(1);
          BufferedImage after = paint(w.content());
          assertTrue(contrast(after) > 2 * contrast(before), "the mountains come out");
        });
  }

  /** How much light changes along the foot of the picture, where the mountains stand. */
  private static double contrast(BufferedImage im) {
    int y = im.getHeight() - 20;
    int low = 255;
    int high = 0;
    for (int x = ProgressNav.WIDTH + 20; x < im.getWidth() - 20; x++) {
      int green = im.getRGB(x, y) >> 8 & 0xff;
      low = Math.min(low, green);
      high = Math.max(high, green);
    }
    return high - low;
  }

  @Test
  void theFilmRunsThroughEveryGameAndEndsOnce() throws Exception {
    Progress p = progress(20);
    Month month = p.month(p.months().get(0));
    int[] ends = new int[1];
    onEvents(
        () -> {
          ProgressBoard board =
              new ProgressBoard(KifuGame.parse(FakeKataGo.game(120, "me", "Lee", "B+R", "")));
          ProgressFilm film =
              new ProgressFilm(
                  window("en-US").texts(),
                  month,
                  p.track(),
                  board,
                  app::knock,
                  () -> ends[0]++,
                  () -> 0);
          film.setSize(800, 600);
          assertTrue(film.total() > 10_000 && film.total() < 40_000, "about a quarter minute");
          for (int at = 0; at <= film.total(); at += 60) film.at(at);
          for (int at = 0; at <= film.total(); at += 700) {
            film.at(at);
            paint(film);
          }
          film.finish();
          film.finish();
        });
    assertTrue(knocks >= month.games().size(), "a stone for every game");
    assertEquals(1, ends[0]);
  }

  @Test
  void theFeedsWordsAreShort() {
    ProgressTexts texts = window("en-US").texts();
    ProgressFeed.End none = ProgressFeed.End.NONE;
    assertEquals(
        "Grading 1 of 9",
        ProgressWindow.words(
            texts, new ProgressFeed.Status(ProgressFeed.Work.GRADING, 0, 9, none, "")));
    assertEquals(
        "Grading 9 of 9",
        ProgressWindow.words(
            texts, new ProgressFeed.Status(ProgressFeed.Work.GRADING, 9, 9, none, "")));
    assertEquals(
        "1 new game",
        ProgressWindow.words(texts, ProgressFeed.Status.idle(ProgressFeed.End.NEW_GAMES, "1")));
    assertEquals("", ProgressWindow.words(texts, ProgressFeed.Status.idle(none, "")));
    assertFalse(
        ProgressWindow.words(texts, ProgressFeed.Status.idle(ProgressFeed.End.NO_FOX, ""))
            .isEmpty());
  }

  @Test
  void whoeverLooksAtThePlayersGoesOnLookingWhenTheFiguresCome() throws Exception {
    Progress p = progress(9);
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.people(people(Set.of()));
          w.go(ProgressNav.Place.PLAYERS);
          assertEquals(ProgressNav.Place.PLAYERS, w.place(), "it needs nobody to be picked");
          w.progress("me", p);
          assertEquals(ProgressNav.Place.PLAYERS, w.place());
          w.player("lee");
          assertTrue(w.page() instanceof ProgressPlayerPage);
          w.people(people(Set.of()));
          assertTrue(w.page() instanceof ProgressPlayerPage, "new grades leave the page open");
          w.page().leave();
        });
  }

  @Test
  void theFeedSaysWhatCameOfKifusAndPlates() {
    ProgressTexts texts = window("en-US").texts();
    assertEquals("12 new games", words(texts, ProgressFeed.End.ADDED, 12, 3));
    assertEquals("These games are here already", words(texts, ProgressFeed.End.ADDED, 0, 3));
    assertEquals("No games in these files", words(texts, ProgressFeed.End.ADDED, 0, 0));
    assertEquals("1 plate hung up", words(texts, ProgressFeed.End.HUNG, 1, 0));
    assertEquals("20 plates hung up", words(texts, ProgressFeed.End.HUNG, 20, 0));
    assertEquals(
        "Grading 1 of 900, 3 h left",
        ProgressWindow.words(
            texts,
            new ProgressFeed.Status(
                ProgressFeed.Work.GRADING, 0, 900, ProgressFeed.End.NONE, "180")));
  }

  private static String words(ProgressTexts texts, ProgressFeed.End end, int done, int total) {
    return ProgressWindow.words(
        texts, new ProgressFeed.Status(ProgressFeed.Work.IDLE, done, total, end, "0"));
  }

  // ---- the page where games come in

  /** What the page of games says, at a width. */
  private static List<String> says(ProgressWindow w, int width) {
    w.go(ProgressNav.Place.GAMES);
    w.page().leave();
    w.page().setSize(width, w.page().heightFor(width));
    TextProbe probe = new TextProbe();
    w.page().paint(probe, width, w.page().heightFor(width));
    return probe.texts.stream().map(TextProbe.Text::words).toList();
  }

  @Test
  void everyQuestionAndEveryStateFitsInEveryLanguage() throws Exception {
    List<String> wrong = new ArrayList<>();
    onEvents(
        () -> {
          for (String language :
              List.of("en-US", "zh-CN", "zh-TW", "zh-HK", "ja-JP", "ko", "th-TH")) {
            ProgressWindow w = window(language);
            w.nothingGraded("me", 5);
            w.go(ProgressNav.Place.GAMES);
            for (ScoutState.Doing doing : ScoutState.Doing.values()) {
              w.games(games(doing.ordinal() % 2 == 0));
              w.opponents(scouting(doing));
              for (int wide : new int[] {688, 704, 924, 1600}) {
                w.page().leave();
                w.page().setSize(wide, w.page().heightFor(wide));
                TextProbe probe = new TextProbe();
                w.page().paint(probe, wide, w.page().heightFor(wide));
                String where = language + " " + wide + " " + doing + ": ";
                List<String> said = probe.texts.stream().map(TextProbe.Text::words).toList();
                for (String key : List.of("choose", "paste", "board", "addFox", "addFolder")) {
                  String button = w.texts().get("games." + key);
                  if (!said.contains(button)) wrong.add(where + button + " is not there");
                }
                for (String clash : probe.clashes()) wrong.add(where + clash);
                for (TextProbe.Text t : probe.texts) {
                  if (t.area().getMinX() < 0 || t.area().getMaxX() > wide) {
                    wrong.add(where + t.words() + " leaves the page");
                  }
                  if (t.words().endsWith("\u2026") && !isName(t.words())) {
                    wrong.add(where + t.words() + " is cut");
                  }
                }
              }
            }
          }
        });
    assertEquals(List.of(), wrong);
  }

  /** Names and what is said about a file with a long name may be cut, the app's words may not. */
  private static boolean isName(String words) {
    return List.of("A player", "Sabaki", "Somebody", "2024-05-06", "\u6211\u7684").stream()
        .anyMatch(words::contains);
  }

  @Test
  void theGamesPageSaysWhatCameInAndAsksWhatItDoesNotKnow() throws Exception {
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.nothingGraded("me", 5);
          w.games(games(false));
          w.opponents(scouting(ScoutState.Doing.OFF));
          List<String> words = says(w, 924);
          assertTrue(
              words.contains("1,234 games added, 21 older ones are yours too"), words.toString());
          assertTrue(words.contains("Which one is you?"), words.toString());
          assertTrue(words.contains("Kim"));
          assertTrue(words.contains("New 40") && words.contains("No date 3"), words.toString());
          assertFalse(words.contains("Fast"), "the depth shows once it is on");
          ProgressGamesPage page = (ProgressGamesPage) w.page();
          assertEquals(ProgressGamesPage.Shown.NEW, page.shown(), "what was brought shows");
          assertEquals(40, page.listed().size());
          page.show(ProgressGamesPage.Shown.ALL);
          w.games(games(false));
          assertEquals(24, page.listed().size(), "turned to once");
          page.show(ProgressGamesPage.Shown.UNDATED);
          assertEquals(3, page.listed().size());

          // a few of them stand where they came in, with their files to check the dates by
          w.games(games(true));
          w.opponents(scouting(ScoutState.Doing.WAITING));
          words = says(w, 924);
          assertTrue(words.stream().anyMatch(t -> t.startsWith("2024-05-06")), words.toString());
          assertEquals(2, words.stream().filter("You were"::equals).count(), words.toString());
          assertTrue(words.contains("Set the date"));
          assertFalse(words.contains("New 5"));
          assertTrue(words.contains("Fast"));
          assertTrue(
              words.contains("118 of 140 opponents")
                  && words.contains("Starts by itself when the engine is free"),
              words.toString());

          ProgressGames all = games(false);
          w.games(new ProgressGames(all.rows().subList(0, 20), all.accounts(), List.of(), null));
          assertEquals(20, page.listed().size(), "nothing is left without a date");
        });
  }

  @Test
  void theGamesPageOpensAsSoonAsThePlayerIsKnown() throws Exception {
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.nobody();
          w.go(ProgressNav.Place.GAMES);
          assertEquals(ProgressNav.Place.OVERVIEW, w.place(), "it asks who is there first");
          w.nothingGraded("me", 0);
          w.games(new ProgressGames(List.of(), List.of(), List.of(), null));
          w.go(ProgressNav.Place.GAMES);
          assertEquals(ProgressNav.Place.GAMES, w.place());
          assertTrue(says(w, 924).contains("No games of yours yet"));
        });
  }

  @Test
  void aSingleGameToGradeIsOneGame() throws Exception {
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.nothingGraded("me", 1);
          w.status(ProgressFeed.Status.idle(ProgressFeed.End.NONE, ""));
          TextProbe seen = new TextProbe();
          w.content().setSize(1200, 820);
          paint(w.content()); // lays it out
          w.content().paint(seen);
          assertTrue(seen.texts.stream().anyMatch(t -> t.words().equals("Grade 1 game")));
        });
  }

  @Test
  void aSlipSavesOnlyWhatItUnderstands() throws Exception {
    List<LocalDate> saved = new ArrayList<>();
    onEvents(
        () -> {
          Slip slip = new Slip(null, window("en-US").texts(), "When", "Write it");
          Component content =
              slip.fill(
                  "2025-03-04",
                  words -> words,
                  words -> words.startsWith("20") ? LocalDate.parse(words) : null,
                  saved::add);
          ProgressField field = find(content, ProgressField.class);
          StudyButton save = null;
          for (StudyButton b : all(content, StudyButton.class, new ArrayList<>())) save = b;
          assertTrue(save.isEnabled());
          field.setText("soon");
          assertFalse(save.isEnabled());
          field.postActionEvent();
          assertEquals(List.of(), saved);
          field.setText("2025-03-05");
          assertTrue(save.isEnabled());
          field.postActionEvent();
          assertEquals(List.of(LocalDate.of(2025, 3, 5)), saved);
        });
  }

  private static <T> T find(Component c, Class<T> kind) {
    return all(c, kind, new ArrayList<>()).get(0);
  }

  private static <T> List<T> all(Component c, Class<T> kind, List<T> into) {
    if (kind.isInstance(c)) into.add(kind.cast(c));
    if (c instanceof Container k) for (Component child : k.getComponents()) all(child, kind, into);
    return into;
  }
}
