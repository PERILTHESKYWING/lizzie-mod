package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.progress.Games;
import featurecat.lizzie.progress.Month;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.KifuGame;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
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
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgressWindowTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  @TempDir Path dir;

  private final List<Integer> opened = new ArrayList<>();
  private int knocks;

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
      };

  private Progress progress(int games) {
    List<PlayerRatings.Game> all = new ArrayList<>();
    String[] others = {"Lee", "Park", "柯潔", "ヒカル"};
    for (int i = 0; i < games; i++) {
      String other = others[i % others.length];
      boolean black = i % 2 == 0;
      double level = 3 + i * 0.01;
      LocalDate day = TODAY.minusDays(games - i);
      all.add(
          Games.game(
              i + 1,
              day,
              black ? "me" : other,
              black ? other : "me",
              black ? level : 3,
              black ? 3 : level,
              i % 3 == 0 ? "B+R" : "W+3.5"));
    }
    return new Progress.Library(all, PlayerDirectory.of(List.of(), List.of()))
        .of("me", TODAY, dir.resolve("progress"));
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

  /** At the size the window opens with, the ten places are all there, the player's own too. */
  @Test
  void theWholeTableOfTheLeagueIsSeenWithoutScrolling() {
    int title = 40;
    assertTrue(
        ProgressLeaguePage.lastRow() <= 820 - title, "ends at " + ProgressLeaguePage.lastRow());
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
            w.progress("me", p);
            for (int width : new int[] {980, 1100, 1200, 1900}) {
              for (ProgressNav.Place place : ProgressNav.Place.values()) {
                w.go(place);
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

  @Test
  void onlyTheFirstFiguresOpenTheLevelPageLaterOnesLeaveTheReaderWhereTheyAre() throws Exception {
    Progress few = progress(5);
    Progress more = progress(9);
    onEvents(
        () -> {
          ProgressWindow w = window("en-US");
          w.progress("me", few);
          assertEquals(ProgressNav.Place.LEVEL, w.place());
          w.go(ProgressNav.Place.AVERAGES);
          w.progress("me", more);
          assertEquals(ProgressNav.Place.AVERAGES, w.place());
          assertEquals(9, w.page().data.games().size());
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
    for (int x = 20; x < im.getWidth() - 20; x++) {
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
}
