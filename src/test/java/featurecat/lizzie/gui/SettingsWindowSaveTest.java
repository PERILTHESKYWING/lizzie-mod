package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.awt.event.ActionEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * What the Settings window leaves behind after Cancel and after Save, in the real application: only
 * what was changed there, and only after Save.
 */
public final class SettingsWindowSaveTest {

  @Test
  void onlyWhatWasChangedAndSavedIsChanged() throws Exception {
    DesktopProbeProcess.requireDisplay();
    Path marker =
        DesktopProbeProcess.run(
            SettingsWindowSaveTest.class, "settings-save", List.of(), List.of("probe"));
    String result = Files.readString(marker);
    assertAll(
        List.of("cancel-changes-nothing", "save-applies-panels", "save-keeps-the-rest").stream()
            .map(
                name -> () -> assertTrue(result.contains(name + "=true\n"), name + "\n" + result)));
  }

  /** Child-process entry point: starts the production application. */
  public static void main(String[] args) throws Exception {
    Path work = Path.of(args[1]);
    Path resultPath = Path.of(args[2]);
    int exitCode = 1;
    try {
      Files.writeString(
          work.resolve("config.txt"),
          "{\"leelaz\":{\"engine-settings-list\":[]},"
              + "\"ui\":{\"autoload-empty\":true,\"first-time-load\":false,\"use-language\":2}}",
          StandardCharsets.UTF_8);
      System.setProperty("lizzie.work.dir", work.toAbsolutePath().toString());
      Lizzie.main(new String[0]);
      StringBuilder result = new StringBuilder();
      report(result, "cancel-changes-nothing", SettingsWindowSaveTest::cancelChangesNothing);
      report(result, "save-applies-panels", SettingsWindowSaveTest::saveAppliesPanels);
      report(result, "save-keeps-the-rest", SettingsWindowSaveTest::saveKeepsWhatWasChosenInMenus);
      Files.writeString(resultPath, result);
      exitCode = 0;
    } catch (Throwable failure) {
      Files.writeString(resultPath, "failure=" + failure);
      failure.printStackTrace(System.err);
    } finally {
      System.exit(exitCode);
    }
  }

  private static void report(StringBuilder result, String name, Callable<Object> probe) {
    AtomicReference<Object> outcome = new AtomicReference<>();
    try {
      SwingUtilities.invokeAndWait(
          () -> {
            try {
              outcome.set(probe.call());
            } catch (Throwable failure) {
              outcome.set(failure);
              failure.printStackTrace(System.err);
            }
          });
    } catch (Exception failure) {
      outcome.set(failure);
    }
    result.append(name).append('=').append(outcome.get()).append('\n');
  }

  private static Object cancelChangesNothing() throws Exception {
    String before = panels() + Lizzie.config.config;
    ConfigDialog2 dialog = new ConfigDialog2();
    changePanels(dialog);
    click(dialog, "Cancel");
    return before.equals(panels() + Lizzie.config.config);
  }

  private static Object saveAppliesPanels() throws Exception {
    ConfigDialog2 dialog = new ConfigDialog2();
    String shown = panels();
    changePanels(dialog);
    click(dialog, "OK");
    boolean changed = "false false false false false false 3".equals(panels());
    ConfigDialog2 again = new ConfigDialog2();
    changePanels(again);
    JComboBox<?> concentration = control(again, "comboSuggestionColorRatio");
    concentration.setSelectedIndex(1);
    click(again, "OK");
    return changed && shown.equals(panels()) ? true : shown + " then " + panels();
  }

  /** Things the menus decide and the window does not show stay as they are when it saves. */
  private static Object saveKeepsWhatWasChosenInMenus() throws Exception {
    Lizzie.config.setMoveNumber(5);
    Lizzie.frame.toggleBestMoves();
    if (!Lizzie.frame.analysisFrame.isVisible()) return "the candidate list did not open";
    click(new ConfigDialog2(), "OK");
    boolean listShown = Lizzie.frame.analysisFrame.isVisible();
    click(new ConfigDialog2(), "OK");
    return listShown && Lizzie.frame.analysisFrame.isVisible() && Lizzie.config.allowMoveNumber == 5
        ? true
        : "list " + listShown + ", move numbers " + Lizzie.config.allowMoveNumber;
  }

  private static void changePanels(ConfigDialog2 dialog) throws Exception {
    for (String name :
        List.of(
            "chkShowCaptured",
            "chkShowWinrate",
            "chkShowVariationGraph",
            "chkShowSubBoard",
            "chkShowStatus",
            "chkShowCoordinates")) {
      SettingsWindowSaveTest.<JCheckBox>control(dialog, name).doClick();
    }
    JComboBox<?> concentration = control(dialog, "comboSuggestionColorRatio");
    concentration.setSelectedIndex(2);
  }

  private static String panels() {
    Config config = Lizzie.config;
    return config.showCaptured
        + " "
        + config.showWinrateGraph
        + " "
        + config.showVariationGraph
        + " "
        + config.showSubBoard
        + " "
        + config.showStatus
        + " "
        + config.showCoordinates
        + " "
        + config.suggestionColorRatio;
  }

  /** Presses a button of the footer without showing the modal window. */
  private static void click(ConfigDialog2 dialog, String command) {
    JButton button = find(dialog.getContentPane(), command);
    button.getActionListeners()[0].actionPerformed(
        new ActionEvent(button, ActionEvent.ACTION_PERFORMED, command));
    dialog.dispose();
  }

  private static JButton find(java.awt.Container root, String command) {
    for (java.awt.Component child : root.getComponents()) {
      if (child instanceof JButton && command.equals(((JButton) child).getActionCommand())) {
        return (JButton) child;
      }
      if (child instanceof java.awt.Container) {
        JButton found = find((java.awt.Container) child, command);
        if (found != null) return found;
      }
    }
    return null;
  }

  @SuppressWarnings("unchecked")
  private static <T> T control(ConfigDialog2 dialog, String field) throws Exception {
    var control = ConfigDialog2.class.getDeclaredField(field);
    control.setAccessible(true);
    return (T) control.get(dialog);
  }
}
