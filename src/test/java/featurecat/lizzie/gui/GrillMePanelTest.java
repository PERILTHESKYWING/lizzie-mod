package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.GrillGrade;
import featurecat.lizzie.training.GrillPicker;
import featurecat.lizzie.training.GrillPuzzle;
import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import java.awt.Component;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class GrillMePanelTest {
  private final long[] now = {200_000};

  private GrillMePanel panel(GrillMeControllerTest.FakeHost host, GrillMeSettings settings) {
    GrillMeController controller = new GrillMeController(host, () -> now[0]);
    GrillMePanel panel =
        new GrillMePanel(
            controller,
            () -> now[0],
            settings,
            new GrillQuips(kind -> null, new Random(4)),
            () -> new Rectangle(0, 0, 800, 800),
            () -> null);
    panel.setSize(GrillMePanel.WIDTH, 900);
    return panel;
  }

  private static void answerQ4(GrillMePanel panel) {
    int[] q4 = Board.convertNameToCoordinates("Q4", 19);
    assertTrue(panel.boardClicked(q4[0], q4[1]));
  }

  /** A maximised window on a laptop leaves the panel 700, 607 or 550 px. */
  @Test
  void everyButtonCanBePressedInAShortWindow() throws Exception {
    for (int height : new int[] {700, 607, 550}) {
      GrillMeControllerTest.FakeHost host = new GrillMeControllerTest.FakeHost();
      List<GrillPuzzle> puzzles = new ArrayList<>();
      BoardHistoryNode node = host.blunder.next().get();
      for (int number = 4; number < 24; number++) {
        GrillMeControllerTest.analysePosition(node);
        node =
            node.add(
                new BoardHistoryNode(
                    GrillMeControllerTest.move(number % 19, 9, number % 2 == 1, number)));
        String played = Board.convertCoordinatesToName(number % 19, 9);
        puzzles.add(new GrillPuzzle(number, number % 2 == 1, played, 12, 6));
      }
      SwingUtilities.invokeAndWait(
          () -> {
            GrillMePanel panel = panel(host, new GrillMeSettings(() -> null));
            panel.setSize(GrillMePanel.WIDTH, height);
            assertTrue(panel.start(puzzles));
            assertButtonsInside(panel, height);
            answerQ4(panel);
            panel.controller().next();
            int[] r4 = Board.convertNameToCoordinates("R4", 19);
            panel.boardClicked(r4[0], r4[1]);
            assertEquals(GrillVerdict.GREAT, panel.controller().grade().verdict());
            assertTrue(panel.controller().award().streakBonus() > 0);
            assertButtonsInside(panel, height);
            panel.controller().finish();
            panel.sync();
            assertEquals(20, panel.controller().session().size());
            assertButtonsInside(panel, height);
            panel.controller().close();
            panel.sync();
          });
    }
  }

  private static void assertButtonsInside(GrillMePanel panel, int height) {
    int seen = 0;
    for (Component child : panel.getComponents()) {
      if (child instanceof GrillButton button && button.isVisible()) {
        seen++;
        int bottom = button.getY() + button.getHeight();
        assertTrue(
            bottom <= height,
            button.getText()
                + " ends at "
                + bottom
                + " of "
                + height
                + " in "
                + panel.controller().phase());
      }
    }
    assertTrue(seen >= 2);
  }

  @Test
  void theRoundPutsTheAnalysisBackBeforeAGameTakesTheBoard() throws Exception {
    GrillMeControllerTest.FakeHost host = new GrillMeControllerTest.FakeHost();
    GrillMePanel panel = panel(host, new GrillMeSettings(() -> null));
    SwingUtilities.invokeAndWait(
        () -> {
          panel.open();
          GrillMePanel.makeWay(panel);
          assertTrue(panel.isVisible(), "the choice of player may stay while a game is opened");
          panel.controller().start(GrillPicker.Side.WHITE);
          assertTrue(host.hidden);
          GrillMePanel.makeWay(panel);
          GrillMePanel.makeWay(null);
        });
    assertFalse(host.hidden, "the AI Coach would keep the round's settings as the player's");
    assertFalse(panel.isVisible());
  }

  @Test
  void aRoundFromAnotherToolShowsThePanelBeforeTheWindowMakesRoom() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          boolean[] shown = {false};
          GrillMePanel[] made = {null};
          GrillMeControllerTest.FakeHost host =
              new GrillMeControllerTest.FakeHost() {
                @Override
                public void relayout() {
                  shown[0] = made[0].isVisible();
                }
              };
          GrillMeControllerTest.analysePuzzle(host);
          GrillMePanel panel = panel(host, new GrillMeSettings(() -> null));
          made[0] = panel;
          assertFalse(panel.isVisible());
          assertTrue(panel.start(panel.controller().blunders()));
          assertTrue(shown[0], "the panel gets its column at once");
          assertTrue(panel.isVisible());
          panel.controller().close();
          panel.sync();
          assertFalse(panel.start(java.util.List.of()));
          assertFalse(panel.isVisible());
        });
  }

  @Test
  void aGoodAnswerPopsUpClawdWithALineOfPraise() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          GrillMeControllerTest.FakeHost host = new GrillMeControllerTest.FakeHost();
          GrillMeControllerTest.analysePuzzle(host);
          GrillMePanel panel = panel(host, new GrillMeSettings(() -> null));
          panel.open();
          panel.controller().start(GrillPicker.Side.WHITE);
          panel.sync();
          answerQ4(panel);

          GrillPopup popup = panel.popup();
          assertTrue(popup.showing());
          assertEquals(GrillQuips.Tone.RIGHT, popup.content().tone());
          assertTrue(
              GrillQuips.FALLBACK.get(GrillQuips.Kind.PERFECT).contains(popup.content().line()));
          assertTrue(popup.content().clawd(), "Clawd acts it out on the board");
          assertEquals(ClawdScene.Kind.SLASH, popup.content().scene(), "a perfect first try");
          panel.sync();
          assertFalse(panel.clawd().isVisible(), "he left the header for the board");
          now[0] += ClawdScene.duration(ClawdScene.Kind.SLASH, 3000);
          popup.tick();
          panel.sync();
          assertTrue(panel.clawd().isVisible(), "and is back once the scene ends");
          panel.controller().close();
          panel.sync();
          assertFalse(popup.showing(), "closing Grill Me takes the pop-up away");
        });
  }

  @Test
  void popUpsCanBeTurnedOffAndClawdLeftOut() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          GrillMeControllerTest.FakeHost host = new GrillMeControllerTest.FakeHost();
          GrillMeControllerTest.analysePuzzle(host);
          GrillMeSettings settings = new GrillMeSettings(() -> null);
          settings.set(GrillMeSettings.Option.POPUPS, false);
          GrillMePanel panel = panel(host, settings);
          panel.open();
          panel.controller().start(GrillPicker.Side.WHITE);
          answerQ4(panel);
          assertFalse(panel.popup().showing());

          settings.set(GrillMeSettings.Option.POPUPS, true);
          settings.set(GrillMeSettings.Option.CLAWD, false);
          panel.controller().retry();
          answerQ4(panel);
          assertTrue(panel.popup().showing());
          assertFalse(panel.popup().content().clawd());
          panel.controller().close();
          panel.sync();
        });
  }

  @Test
  void theSettingsSwitchShowsTheEnginesHints() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          GrillMeControllerTest.FakeHost host = new GrillMeControllerTest.FakeHost();
          GrillMeSettings settings = new GrillMeSettings(() -> null);
          GrillMePanel panel = panel(host, settings);
          panel.open();
          panel.controller().start(GrillPicker.Side.WHITE);
          assertEquals(Boolean.FALSE, host.hints);

          GrillToggle hints = toggle(panel, "hintsToggle");
          assertFalse(hints.isVisible(), "settings are closed");
          gear(panel).doClick();
          assertTrue(panel.settingsOpen());
          assertTrue(hints.isVisible() && hints.getHeight() >= GrillToggle.HEIGHT);
          assertFalse(hints.isOn());
          hints.doClick();

          assertTrue(settings.hints());
          assertEquals(Boolean.TRUE, host.hints);
          panel.controller().close();
          panel.sync();
        });
  }

  @Test
  void theHeaderHasNoTitleOnlyClawdOnTheLeftWithoutSigns() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          GrillMeControllerTest.FakeHost host = new GrillMeControllerTest.FakeHost();
          GrillMePanel panel = panel(host, new GrillMeSettings(() -> null));
          panel.open();
          panel.controller().start(GrillPicker.Side.WHITE);
          panel.sync();
          panel.doLayout();
          CoachClawd clawd = panel.clawd();
          assertEquals(GrillMePanel.PAD, clawd.getX() + clawd.scaledArtLeft());
          assertTrue(clawd.getX() + clawd.getWidth() < gear(panel).getX(), "clear of the buttons");
          assertFalse(clawd.showsSigns(), "no signs next to him in the header");
          panel.controller().close();
          panel.sync();
        });
  }

  @Test
  void eachKindOfAnswerGetsItsOwnScene() {
    assertEquals(ClawdScene.Kind.SLASH, GrillMePanel.scene(award(GrillVerdict.PERFECT, true)));
    assertEquals(ClawdScene.Kind.PEEK_UP, GrillMePanel.scene(award(GrillVerdict.PERFECT, false)));
    assertEquals(ClawdScene.Kind.PEEK_UP, GrillMePanel.scene(award(GrillVerdict.GREAT, true)));
    assertEquals(ClawdScene.Kind.PEEK_UP, GrillMePanel.scene(award(GrillVerdict.GOOD, true)));
    assertEquals(ClawdScene.Kind.PEEK_SIDE, GrillMePanel.scene(award(GrillVerdict.BETTER, true)));
    assertEquals(ClawdScene.Kind.KNOCK, GrillMePanel.scene(award(GrillVerdict.MISS, true)));
    GrillGrade same = new GrillGrade("D7", GrillVerdict.GOOD, 9, 3, "Q4", false, true, 800, false);
    assertEquals(
        ClawdScene.Kind.KNOCK, GrillMePanel.scene(new GrillSession.Award(same, 0, 0, 0, true)));
  }

  @Test
  void showingTheAnswerHasClawdPlayTheEnginesStone() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          GrillMeControllerTest.FakeHost host = new GrillMeControllerTest.FakeHost();
          GrillMeControllerTest.analysePuzzle(host);
          GrillMePanel panel = panel(host, new GrillMeSettings(() -> null));
          panel.open();
          panel.controller().start(GrillPicker.Side.WHITE);
          panel.sync();
          panel.controller().reveal();
          panel.sync();

          GrillPopup.Content content = panel.popup().content();
          assertEquals(ClawdScene.Kind.PLAY_STONE, content.scene());
          assertTrue(
              java.util.Arrays.equals(panel.controller().marks().best(), content.target()),
              "on the engine's point");
          assertFalse(content.blackStone(), "White to play");
          panel.controller().close();
          panel.sync();
        });
  }

  @Test
  void aFightAsksToKeepFightingAndPopsUpWhenTheEngineHitsBack() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          GrillMeControllerTest.FakeHost host = new GrillMeControllerTest.FakeHost();
          GrillMeControllerTest.analyseFight(host);
          GrillMePanel panel = panel(host, new GrillMeSettings(() -> null));
          panel.open();
          panel.controller().start(GrillPicker.Side.WHITE);
          answerQ4(panel);
          GrillButton keep = field(panel, "primaryButton", GrillButton.class);
          assertTrue(keep.isVisible());
          assertEquals("Keep fighting", keep.getText());
          GrillPopup.Content stone = panel.popup().content();
          assertEquals(ClawdScene.Kind.PLAY_STONE, stone.scene(), "Clawd plays the reply");
          assertTrue(
              java.util.Arrays.equals(Board.convertNameToCoordinates("R3", 19), stone.target()));
          assertTrue(stone.blackStone(), "the engine has Black here");
          assertEquals(
              GrillQuips.Tone.RIGHT, stone.tone(), "with the line for the player's answer");

          keep.doClick();
          assertEquals(GrillMeController.Phase.REPLYING, panel.controller().phase());
          GrillMeControllerTest.analyse(
              host.current.getData(),
              1000,
              52,
              1.0,
              GrillMeControllerTest.candidate("Q3", 700, 52, 1.0),
              GrillMeControllerTest.candidate("K10", 200, 41, -2));
          now[0] += 500;
          panel.controller().tick();
          panel.sync();

          assertEquals(2, panel.controller().fightMove());
          assertEquals(
              ClawdScene.Kind.PLAY_STONE,
              panel.popup().content().scene(),
              "the next line waits for Clawd's scene");
          now[0] += ClawdScene.duration(ClawdScene.Kind.PLAY_STONE, 3000);
          panel.popup().tick();
          panel.sync();
          assertTrue(panel.popup().showing());
          assertTrue(
              GrillQuips.FALLBACK
                  .get(GrillQuips.Kind.FIGHT)
                  .contains(panel.popup().content().line()));

          now[0] += GrillPopup.Timeline.total(panel.popup().content().line());
          panel.popup().tick();
          int[] q3 = Board.convertNameToCoordinates("Q3", 19);
          assertTrue(panel.boardClicked(q3[0], q3[1]));
          panel.sync();
          assertTrue(panel.controller().fightWon());
          assertEquals(ClawdScene.Kind.SLASH, panel.popup().content().scene(), "fight won");
          assertTrue(
              GrillQuips.FALLBACK
                  .get(GrillQuips.Kind.FIGHT_WON)
                  .contains(panel.popup().content().line()));
          panel.controller().close();
          panel.sync();
        });
  }

  private static GrillSession.Award award(GrillVerdict verdict, boolean firstTry) {
    GrillGrade grade = new GrillGrade("Q4", verdict, 1, 0.5, "Q4", false, false, 800, false);
    return new GrillSession.Award(grade, 100, 0, 1, firstTry);
  }

  private static GrillToggle toggle(GrillMePanel panel, String name) {
    return field(panel, name, GrillToggle.class);
  }

  private static javax.swing.JButton gear(GrillMePanel panel) {
    return field(panel, "gearButton", javax.swing.JButton.class);
  }

  private static <T> T field(Object owner, String name, Class<T> type) {
    try {
      java.lang.reflect.Field field = owner.getClass().getDeclaredField(name);
      field.setAccessible(true);
      return type.cast(field.get(owner));
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  @Test
  void aNewRoundShowsItsFirstRevealedAnswerToo() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          GrillMeControllerTest.FakeHost host = new GrillMeControllerTest.FakeHost();
          GrillMeControllerTest.analysePuzzle(host);
          GrillMePanel panel = panel(host, new GrillMeSettings(() -> null));
          panel.open();
          for (int round = 1; round <= 2; round++) {
            panel.controller().start(GrillPicker.Side.WHITE);
            panel.sync();
            assertFalse(panel.popup().showing(), "round " + round + " starts without a pop-up");
            panel.controller().reveal();
            panel.sync();
            assertTrue(panel.popup().showing(), "round " + round);
          }
          panel.controller().close();
          panel.sync();
        });
  }
}
