package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.awt.Color;
import java.awt.event.ActionEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JTable;
import javax.swing.JTextField;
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
        List.of(
                "cancel-changes-nothing",
                "save-applies-panels",
                "save-keeps-the-rest",
                "save-in-a-round",
                "odd-numbers",
                "system-font",
                "engine-section-replaced",
                "blunder-rows",
                "panel-choice-cancel",
                "saved-layout",
                "order-window",
                "digits-only",
                "closed-window",
                "save-failure-shown")
            .stream()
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
      report(result, "save-in-a-round", SettingsWindowSaveTest::whatARoundHidesIsNotSaved);
      report(result, "odd-numbers", SettingsWindowSaveTest::oddNumbersDoNotStopTheSave);
      report(result, "system-font", SettingsWindowSaveTest::systemFontStaysChosen);
      report(result, "engine-section-replaced", SettingsWindowSaveTest::newEngineSectionIsKept);
      report(result, "blunder-rows", SettingsWindowSaveTest::addedBlunderRowsKeepTheOthers);
      report(result, "panel-choice-cancel", SettingsWindowSaveTest::cancelledPanelChoice);
      report(result, "saved-layout", SettingsWindowSaveTest::savedLayoutClosesTheFloatingBoard);
      report(result, "order-window", SettingsWindowSaveTest::closedOrderWindowRests);
      report(result, "digits-only", SettingsWindowSaveTest::lettersAreNoNumbers);
      report(result, "closed-window", SettingsWindowSaveTest::aClosedWindowIsLetGo);
      report(result, "save-failure-shown", SettingsWindowSaveTest::aFailedSaveSaysSo);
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

  /** What a Grill Me round hides on the board for a while is still switched on. */
  private static Object whatARoundHidesIsNotSaved() throws Exception {
    Lizzie.config.setShowNextMoves(true, true);
    LiveGrillMeHost round =
        new LiveGrillMeHost(
            Lizzie.frame, () -> Lizzie.board, () -> Lizzie.leelaz, () -> Lizzie.config);
    round.hideAnalysis();
    try {
      click(new ConfigDialog2(), "OK");
    } finally {
      round.restoreAnalysis();
    }
    return Lizzie.config.uiConfig.optBoolean("show-next-moves", true)
        && Lizzie.config.uiConfig.optBoolean("show-next-move-blunder", true)
        && Lizzie.config.uiConfig.optBoolean("show-title-wr", true);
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

  private static Object oddNumbersDoNotStopTheSave() throws Exception {
    ConfigDialog2 dialog = new ConfigDialog2();
    type(dialog, "txtLimitBestMoveNum", "99999999999");
    type(dialog, "txtMinPlayoutRatioForStats", "1.2.3");
    type(dialog, "txtMaxAnalyzeTime", "0");
    click(dialog, "OK");
    ConfigDialog2 second = new ConfigDialog2();
    String unlimited = SettingsWindowSaveTest.<JTextField>control(second, FIELD_TIME).getText();
    type(second, "txtLimitBestMoveNum", "7");
    type(second, "txtMinPlayoutRatioForStats", "7");
    click(second, "OK");
    ConfigDialog2 third = new ConfigDialog2();
    String percent = SettingsWindowSaveTest.<JTextField>control(third, FIELD_RATIO).getText();
    third.dispose();
    String seen = unlimited + " " + percent + " " + Lizzie.config.limitMaxSuggestion;
    return "0 7.0 7".equals(seen) ? true : seen;
  }

  private static final String FIELD_TIME = "txtMaxAnalyzeTime";
  private static final String FIELD_RATIO = "txtMinPlayoutRatioForStats";

  private static void type(ConfigDialog2 dialog, String field, String text) throws Exception {
    SettingsWindowSaveTest.<JTextField>control(dialog, field).setText(text);
  }

  private static Object systemFontStaysChosen() throws Exception {
    ConfigDialog2 dialog = new ConfigDialog2();
    dialog.switchTab(1);
    SettingsWindowSaveTest.<JComboBox<?>>control(dialog, "cmbFontName").setSelectedIndex(1);
    click(dialog, "OK");
    ConfigDialog2 again = new ConfigDialog2();
    again.switchTab(1);
    int shown =
        SettingsWindowSaveTest.<JComboBox<?>>control(again, "cmbFontName").getSelectedIndex();
    click(again, "OK");
    return shown == 1 && "Dialog.plain".equals(Lizzie.config.theme.fontName())
        ? true
        : shown + " " + Lizzie.config.theme.fontName();
  }

  /** Automatic setup and engine management replace the section while the window may be open. */
  private static Object newEngineSectionIsKept() throws Exception {
    ConfigDialog2 dialog = new ConfigDialog2();
    type(dialog, "txtLimitBranchLength", "33");
    Lizzie.config.saveConfigSections(Lizzie.config.uiConfig, Lizzie.config.leelazConfig);
    boolean ponder = Lizzie.config.playponder;
    SettingsWindowSaveTest.<JCheckBox>control(dialog, "chkPonder").setSelected(!ponder);
    click(dialog, "OK");
    boolean saved = Lizzie.config.leelazConfig.optBoolean("play-ponder", ponder);
    return saved != ponder ? true : "play-ponder stayed " + saved;
  }

  /** A threshold there twice, or a blank one, made the whole table count as broken. */
  private static Object addedBlunderRowsKeepTheOthers() throws Exception {
    ConfigDialog2 dialog = new ConfigDialog2();
    dialog.switchTab(1);
    JTable table = control(dialog, "tblBlunderNodes");
    ConfigDialog2.BlunderNodeTableModel rows =
        (ConfigDialog2.BlunderNodeTableModel) table.getModel();
    int before = rows.getRowCount();
    rows.addRow(null, Color.WHITE);
    rows.addRow(-7.0, Color.GREEN);
    rows.addRow(-12.0, Color.PINK);
    click(dialog, "OK");
    var saved = Lizzie.config.blunderNodeColors.orElseThrow();
    return saved.size() == before + 1
            && Color.GREEN.equals(saved.get(-7.0))
            && Color.PINK.equals(saved.get(-12.0))
        ? true
        : saved;
  }

  /** The other window for the panels shows each choice at once and has to take it back whole. */
  private static Object cancelledPanelChoice() throws Exception {
    Lizzie.config.setShowComment(true);
    SetCustomMode dialog = new SetCustomMode(-1, false, Lizzie.frame);
    SettingsWindowSaveTest.<JCheckBox>field(dialog, "commentPanel").doClick();
    boolean hidden = !Lizzie.config.showComment;
    SettingsWindowSaveTest.<JButton>field(dialog, "btnCancel").doClick();
    dialog.dispose();
    return hidden && Lizzie.config.showComment && Lizzie.config.uiConfig.getBoolean("show-comment");
  }

  private static Object savedLayoutClosesTheFloatingBoard() throws Exception {
    Lizzie.config.saveCustomMode(1);
    Lizzie.frame.toggleIndependentSubBoard();
    boolean opened = Lizzie.frame.independentSubBoard.isVisible();
    Lizzie.config.loadCustomLayout(1);
    return opened
        && !Lizzie.frame.independentSubBoard.isVisible()
        && !Lizzie.config.isShowingIndependentSub;
  }

  private static Object closedOrderWindowRests() throws Exception {
    SuggestionInfoOrderSettings window = new SuggestionInfoOrderSettings(Lizzie.frame);
    window.setModal(false);
    window.setVisible(true);
    javax.swing.Timer preview = field(window, "timer");
    boolean drawn = preview.isRunning();
    window.setVisible(false);
    window.dispose();
    return drawn && !preview.isRunning();
  }

  /** A letter in one of these fields closed the window without keeping the number. */
  private static Object lettersAreNoNumbers() throws Exception {
    SetReplayTime window = new SetReplayTime();
    JTextField time = field(window, "time");
    time.setText("7x50");
    find(window.getContentPane(), "OK").doClick();
    window.dispose();
    double seconds = Lizzie.config.replayBranchIntervalSeconds;
    return seconds == 0.75 ? true : seconds;
  }

  /** Cancel used to leave the theme page's timer running, which kept the whole window alive. */
  private static Object aClosedWindowIsLetGo() throws Exception {
    ConfigDialog2 dialog = new ConfigDialog2();
    dialog.switchTab(1);
    javax.swing.Timer preview = field(dialog, "timer");
    boolean drawn = preview.isRunning();
    SwingUtilities.invokeLater(() -> find(dialog.getContentPane(), "Cancel").doClick());
    dialog.showUntilClosed();
    return drawn && !preview.isRunning() && !dialog.isDisplayable();
  }

  private static Object aFailedSaveSaysSo() throws Exception {
    AtomicReference<IOException> shown = new AtomicReference<>();
    ConfigDialog2 dialog =
        new ConfigDialog2() {
          @Override
          void showSaveFailure(IOException failure) {
            shown.set(failure);
          }
        };
    Path config = Path.of(Lizzie.config.getConfigFilePath());
    Files.delete(config);
    Files.createDirectories(config.resolve("in the way"));
    click(dialog, "OK");
    return shown.get() != null;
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

  private static <T> T control(ConfigDialog2 dialog, String name) throws Exception {
    return field(dialog, name);
  }

  @SuppressWarnings("unchecked")
  private static <T> T field(Object owner, String name) throws Exception {
    var field = owner.getClass().getDeclaredField(name);
    field.setAccessible(true);
    return (T) field.get(owner);
  }
}
