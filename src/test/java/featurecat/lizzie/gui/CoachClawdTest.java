package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.gui.ClawdMotion.Act;
import featurecat.lizzie.training.MoveVerdict;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class CoachClawdTest {
  private final long[] now = {1_000_000};

  @Test
  void aGameStartsWithAHelloWave() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          CoachClawd clawd = clawd(new ClawdSetting(() -> null), () -> {});
          assertFalse(clawd.wanted(), "no room is taken before a game starts");

          clawd.start();
          clawd.update(yourTurn("Q16", MoveVerdict.GOOD));

          assertTrue(clawd.wanted());
          assertEquals(Act.HELLO, clawd.act(), "the rated move at the start is not replayed");
          now[0] += ClawdMotion.duration(Act.HELLO);
          assertNull(clawd.act());
          clawd.stop();
          assertFalse(clawd.wanted());
        });
  }

  @Test
  void anotherPanelCanSetTheMoodAndPlayAReaction() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          ClawdSetting setting = new ClawdSetting(() -> null);
          CoachClawd clawd = clawd(setting, () -> {});
          clawd.show(ClawdMotion.Mood.THINKING, Act.STAR, null);
          assertNull(clawd.act(), "nothing plays before it starts");

          clawd.start();
          clawd.show(ClawdMotion.Mood.THINKING, Act.STAR, null);

          assertEquals(ClawdMotion.Mood.THINKING, clawd.mood());
          assertEquals(Act.STAR, clawd.act());
          now[0] += ClawdMotion.duration(Act.STAR);
          setting.setOn(false);
          clawd.show(ClawdMotion.Mood.IDLE, Act.NOD, null);
          assertEquals(ClawdMotion.Mood.IDLE, clawd.mood());
          assertNull(clawd.act(), "turned off, it plays nothing");
        });
  }

  @Test
  void signsCanBeLeftOutWhileEverythingElseStillMoves() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          CoachClawd clawd = clawd(new ClawdSetting(() -> null), () -> {});
          clawd.start();
          clawd.show(ClawdMotion.Mood.THINKING, Act.STAR, null);
          long start = now[0];
          boolean signed = false;
          for (long t = 0; t < 4000; t += 20) {
            signed |= clawd.pose(start + t).mark() != ClawdSprite.Mark.NONE;
          }
          assertTrue(signed, "thinking dots and a star's sparkles by default");

          clawd.showSigns(false);
          assertFalse(clawd.showsSigns());
          java.util.Set<ClawdSprite.Pose> poses = new java.util.HashSet<>();
          for (long t = 0; t < 4000; t += 20) {
            ClawdSprite.Pose pose = clawd.pose(start + t);
            assertEquals(ClawdSprite.Mark.NONE, pose.mark(), "at " + t);
            poses.add(pose);
          }
          assertTrue(poses.size() > 1, "he still moves");
        });
  }

  @Test
  void theCloseButtonTurnsClawdOffAfterItWavesBye() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          ClawdSetting setting = new ClawdSetting(() -> null);
          AtomicInteger relayouts = new AtomicInteger();
          CoachClawd clawd = clawd(setting, relayouts::incrementAndGet);
          clawd.start();
          clawd.update(yourTurn(null, null));
          now[0] += ClawdMotion.duration(Act.HELLO);

          clawd.turnOff();

          assertFalse(setting.isOn());
          assertEquals(Act.BYE, clawd.act());
          assertTrue(clawd.wanted(), "keeps its room while it waves bye");
          clawd.update(yourTurn("R4", MoveVerdict.BRILLIANT));
          assertEquals(Act.BYE, clawd.act(), "nothing cuts off the goodbye");
          now[0] += ClawdMotion.duration(Act.BYE);
          clawd.tick();
          assertFalse(clawd.wanted());
          assertEquals(1, relayouts.get(), "the panel gives back the room once");
        });
  }

  @Test
  void clickingClawdMakesItHopAndHoveringShowsTheCloseButton() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          CoachClawd clawd = clawd(new ClawdSetting(() -> null), () -> {});
          clawd.setSize(CoachClawd.WIDTH, CoachClawd.HEIGHT);
          clawd.start();
          clawd.update(yourTurn(null, null));
          now[0] += ClawdMotion.duration(Act.HELLO);
          Rectangle body = clawd.body();
          Rectangle close = clawd.closeButton();

          assertFalse(clawd.contains(close.x + close.width / 2, close.y + 1), "× only on hover");
          assertFalse(clawd.contains(0, 0), "the empty room stays the panel's");
          mouse(clawd, MouseEvent.MOUSE_MOVED, body.x + body.width / 2, body.y + body.height / 2);
          assertTrue(clawd.contains(close.x + close.width / 2, close.y + close.height / 2));
          mouse(clawd, MouseEvent.MOUSE_CLICKED, body.x + body.width / 2, body.y + 20);
          assertEquals(Act.PET, clawd.act());
        });
  }

  @Test
  void clawdOnlyUsesSpareRoomAndNeverOverlapsTheHistoryOrTheButtons() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          for (CoachPanelState state : List.of(liveState(), blunderState())) {
            for (int height : new int[] {420, 560, 700, 860, 1100}) {
              CoachPanel panel = panel(state, height, true);
              CoachClawd clawd = field(panel, "clawd", CoachClawd.class);
              CoachHistoryView history = field(panel, "history", CoachHistoryView.class);
              JComponent actions = field(panel, "actions", JComponent.class);
              CoachPanel without = panel(state, height, false);
              int rowsWithout = rows(field(without, "history", CoachHistoryView.class), state);
              if (!clawd.isVisible()) {
                continue;
              }
              Rectangle bounds = clawd.getBounds();
              assertFalse(bounds.intersects(history.getBounds()), "history at " + height);
              assertFalse(bounds.intersects(actions.getBounds()), "buttons at " + height);
              assertEquals(actions.getY(), bounds.y + bounds.height, "stands on the buttons");
              assertTrue(
                  rows(history, state) >= Math.min(1, rowsWithout),
                  "never takes the last row at " + height);
              assertTrue(
                  rowsWithout - rows(history, state) <= 1, "costs one row at most at " + height);
            }
          }
          assertFalse(
              field(panel(liveState(), 300, true), "clawd", CoachClawd.class).isVisible(),
              "a short window keeps its room for the coach");
          assertTrue(
              field(panel(blunderState(), 860, true), "clawd", CoachClawd.class).isVisible(),
              "Clawd stays during a blunder decision");
        });
  }

  @Test
  void turnedOffClawdLeavesTheLayoutAsItWas() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          CoachPanel off = panel(liveState(), 860, false);
          CoachPanel never = new CoachPanel(null, () -> null);
          setField(never, "state", liveState());
          never.setVisible(true);
          never.setSize(CoachPanel.WIDTH, 860);
          layoutTree(never);

          assertFalse(field(off, "clawd", CoachClawd.class).isVisible());
          assertEquals(
              field(never, "history", CoachHistoryView.class).getBounds(),
              field(off, "history", CoachHistoryView.class).getBounds());
        });
  }

  @Test
  void theSettingIsOnByDefaultAndSavedWhenItChanges() throws Exception {
    SavingConfig config = SavingConfig.create();
    ClawdSetting setting = new ClawdSetting(() -> config);

    assertTrue(setting.isOn());
    setting.setOn(false);
    assertFalse(config.uiConfig.getBoolean(ClawdSetting.KEY));
    assertEquals(1, config.saves);
    setting.setOn(false);
    assertEquals(1, config.saves, "an unchanged value is not saved again");
    assertFalse(new ClawdSetting(() -> config).isOn(), "the coach setup reads the same value");
    ClawdSetting noConfig = new ClawdSetting(() -> null);
    noConfig.setOn(false);
    assertFalse(noConfig.isOn());
  }

  @Test
  void theCoachSetupSwitchShowsAndChangesTheSetting() throws Exception {
    SavingConfig config = SavingConfig.create();
    ClawdSetting setting = new ClawdSetting(() -> config);
    setting.setOn(false);
    SwingUtilities.invokeAndWait(
        () -> {
          CoachSetupForm form =
              new CoachSetupForm(
                  (key, fallback) -> fallback,
                  new CoachSetupContext(true, 7.5, 9, setting),
                  () -> {});
          CoachSetupWidgets.Switch toggle = formField(form, "clawd");
          assertFalse(toggle.isOn());
          assertFalse(toggle.isVisible(), "it lives under More settings");

          form.restore(featurecat.lizzie.training.HumanSlTrainingConfig.builder().build(), true);
          form.setSize(form.getPreferredSize());
          form.doLayout();
          assertTrue(toggle.isVisible() && toggle.getWidth() > 0);
          toggle.setOn(true, true);

          assertTrue(setting.isOn());
          assertTrue(config.uiConfig.getBoolean(ClawdSetting.KEY));
        });
  }

  @Test
  void aClawdWithoutCloseButtonCannotBeHiddenByAccident() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          ClawdSetting setting = new ClawdSetting(() -> null);
          CoachClawd clawd = new CoachClawd(setting, () -> {}, () -> now[0], 1.5, false);
          clawd.setSize(clawd.scaledWidth(), clawd.scaledHeight());
          assertEquals((int) Math.round(CoachClawd.WIDTH * 1.5), clawd.scaledWidth());
          clawd.start();
          clawd.show(ClawdMotion.Mood.IDLE, null, null);
          Rectangle body = clawd.body();
          Rectangle close = clawd.closeButton();
          mouse(clawd, MouseEvent.MOUSE_MOVED, body.x + body.width / 2, body.y + body.height / 2);
          mouse(
              clawd,
              MouseEvent.MOUSE_CLICKED,
              close.x + close.width / 2,
              close.y + close.height / 2);

          assertTrue(setting.isOn(), "only the settings switch turns this Clawd off");
          assertTrue(
              clawd.body().height > CoachClawd.HEIGHT - ClawdMotion.HEADROOM, "drawn larger");
        });
  }

  private CoachClawd clawd(ClawdSetting setting, Runnable onShownChanged) {
    return new CoachClawd(setting, onShownChanged, () -> now[0]);
  }

  private static void mouse(CoachClawd clawd, int id, int x, int y) {
    clawd.dispatchEvent(new MouseEvent(clawd, id, 0, 0, x, y, 1, false, MouseEvent.BUTTON1));
  }

  private static int rows(CoachHistoryView history, CoachPanelState state) {
    return state.history() == null
        ? 0
        : CoachHistoryView.rowsThatFit(history.getHeight(), state.history().recent().size());
  }

  private static CoachPanel panel(CoachPanelState state, int height, boolean clawdOn) {
    CoachPanel panel = new CoachPanel(null, () -> null);
    setField(panel, "state", state);
    CoachClawd clawd = field(panel, "clawd", CoachClawd.class);
    if (clawdOn) {
      clawd.start();
      clawd.update(state);
    }
    panel.setVisible(true);
    panel.setSize(CoachPanel.WIDTH, height);
    layoutTree(panel);
    return panel;
  }

  private static CoachPanelState yourTurn(String move, MoveVerdict verdict) {
    CoachPanelState.MoveCard card =
        move == null
            ? null
            : new CoachPanelState.MoveCard("Your last move", move, "", verdict, "", "", false);
    return new CoachPanelState(
        "3 dan AI",
        "Plays White",
        "Your turn",
        CoachPanelState.Tone.ACTIVE,
        false,
        "You",
        "",
        "AI",
        "",
        "",
        null,
        card,
        null,
        null,
        null);
  }

  private static CoachPanelState liveState() {
    List<CoachPanelState.Tally> tallies = new ArrayList<>();
    for (MoveVerdict verdict : MoveVerdict.values()) {
      tallies.add(new CoachPanelState.Tally(verdict, verdict.name(), 2));
    }
    List<CoachPanelState.Row> rows = new ArrayList<>();
    for (int i = 0; i < CoachPanelState.RECENT_ROWS; i++) {
      rows.add(
          new CoachPanelState.Row(60 - i, "#" + (60 - i), "Q4", MoveVerdict.GOOD, "Good", "+1%"));
    }
    return new CoachPanelState(
        "3 dan AI",
        "Plays White",
        "Your turn",
        CoachPanelState.Tone.ACTIVE,
        false,
        "You",
        "0 captured",
        "AI",
        "0 captured",
        "Time",
        new CoachPanelState.WinChance("Estimated", new double[] {50, 55, 60}, Double.NaN),
        new CoachPanelState.MoveCard(
            "Your last move",
            "#60 · Q4",
            "+1%",
            MoveVerdict.GOOD,
            "Good",
            "Same as the AI.",
            false),
        null,
        null,
        new CoachPanelState.History("Latest moves", tallies, rows, false));
  }

  private static CoachPanelState blunderState() {
    CoachPanelState live = liveState();
    return new CoachPanelState(
        live.title(),
        live.subtitle(),
        "Your call",
        CoachPanelState.Tone.WARNING,
        false,
        live.humanLine(),
        live.humanDetail(),
        live.aiLine(),
        live.aiDetail(),
        live.timeLine(),
        live.winChance(),
        null,
        new CoachPanelState.Prompt(
            true,
            "Blunder",
            MoveVerdict.BLUNDER,
            "Move 61 · R3",
            "Win chance −25%",
            "about 14 points lost",
            "At 3 dan level your win chance fell from 64% to 39%.",
            List.of(
                new CoachPanelState.Choice(
                    CoachPanelState.Action.RETRY, "Play it again", CoachButton.Kind.PRIMARY),
                new CoachPanelState.Choice(
                    CoachPanelState.Action.CONTINUE, "Keep it", CoachButton.Kind.WARM_QUIET))),
        null,
        live.history());
  }

  private static void layoutTree(Container container) {
    container.doLayout();
    for (Component child : container.getComponents()) {
      if (child instanceof Container nested) layoutTree(nested);
    }
  }

  @SuppressWarnings("unchecked")
  private static <T> T formField(CoachSetupForm form, String name) {
    try {
      Field field = CoachSetupForm.class.getDeclaredField(name);
      field.setAccessible(true);
      return (T) field.get(form);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static <T> T field(CoachPanel panel, String name, Class<T> type) {
    try {
      Field field = CoachPanel.class.getDeclaredField(name);
      field.setAccessible(true);
      return type.cast(field.get(panel));
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static void setField(CoachPanel panel, String name, Object value) {
    try {
      Field field = CoachPanel.class.getDeclaredField(name);
      field.setAccessible(true);
      field.set(panel, value);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  /** A config that counts saves instead of writing a file; made without running Config(). */
  static final class SavingConfig extends Config {
    int saves;

    SavingConfig() throws Exception {
      super();
    }

    static SavingConfig create() throws Exception {
      Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
      unsafe.setAccessible(true);
      SavingConfig config =
          (SavingConfig) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(SavingConfig.class);
      config.uiConfig = new JSONObject();
      return config;
    }

    @Override
    public void save() {
      saves++;
    }
  }
}
