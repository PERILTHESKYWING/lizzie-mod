package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.progress.Games;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Training;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import java.awt.Point;
import java.awt.geom.Rectangle2D;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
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
}
