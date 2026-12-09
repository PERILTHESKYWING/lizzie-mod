package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.training.GrillPicker;
import java.awt.Rectangle;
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
            () -> new Rectangle(0, 0, 800, 800));
    panel.setSize(GrillMePanel.WIDTH, 900);
    return panel;
  }

  private static void answerQ4(GrillMePanel panel) {
    int[] q4 = Board.convertNameToCoordinates("Q4", 19);
    assertTrue(panel.boardClicked(q4[0], q4[1]));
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
          assertTrue(popup.content().clawd(), "Clawd rides the pop-up");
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
  void theTitleShrinksRatherThanRunUnderClawdsSigns() {
    java.awt.Graphics2D g =
        new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            .createGraphics();
    assertEquals(28, GrillMePanel.titleSize(g, 400));
    int tight = GrillMePanel.titleSize(g, 60);
    assertTrue(tight < 28 && tight >= 20, "never below 20: " + tight);
    assertEquals(20, GrillMePanel.titleSize(g, 5));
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
}
