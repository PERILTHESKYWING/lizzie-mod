package featurecat.lizzie.gui;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The entries of View → Tool bar → Top tool bar → Custom items, each with the strings that name its
 * controls in the top toolbar. The toolbar's own ⚙ choice is kept per control, so an entry counts
 * as switched on only when that choice shows its controls too.
 */
enum TopBarGroup {
  BASIC(
      false,
      "Menu.btnNewFile.toolTipText",
      "Menu.btnOpen.toolTipText",
      "Menu.btnSave.toolTipText",
      "Menu.foxKifuButton",
      "Menu.tencentKifuButton",
      "Menu.ogsKifuButton",
      "Menu.playerStrengthEstimateButton",
      "Menu.autoSetupButton",
      "Menu.btnAnalyze.btnFlashAnalyze",
      "FunctionSearch.title",
      "Menu.btnHawkeye.toolTipText",
      "Menu.btnRankMark.toolTipText",
      "Menu.btnChangeTurn.toolTipText",
      "Menu.btnSetMain.toolTipText",
      "Menu.btnBackMain.toolTipText",
      "Menu.btnContrlPanel.toolTipText",
      "Menu.btnMarkup.toolTipText"),
  PLAY(
      false,
      "Menu.playBlackToolTipText",
      "Menu.playWhiteToolTipText",
      "Menu.playAlternatelyToolTipText",
      "Menu.playPassToolTipText"),
  FORCE(
      false,
      "Menu.selectAllowToolTipText",
      "Accessibility.allowMoveOptions",
      "Menu.selectAvoidToolTipText",
      "Accessibility.avoidMoveOptions",
      "Menu.clearSelectToolTipText"),
  GAME(
      false,
      "Menu.newGameBtn",
      "Menu.pauseGameBtn",
      "EngineGameParameters.entry",
      "Menu.resignBtn"),
  PDA(true, "Menu.separateLblPda"),
  BREADTH(true, "Menu.separateLblWrn"),
  TIME_LIMIT(true, "Menu.lblLimit", "Menu.chkTime"),
  VISIT_LIMIT(true, "Menu.lblLimit", "Menu.chkPlayOut"),
  CANDIDATE_LIMIT(true, "Menu.lblLimit", "Menu.lblSuggestionLimit"),
  ANALYZED_SIDES(true, "Menu.lblShowAnalyze", "Menu.Black", "Menu.White"),
  CANDIDATE_SIDES(true, "Menu.lblShowCandidate", "Menu.Black", "Menu.White"),
  CANDIDATE_INFO(true, "Menu.lblShowCandidate", "Menu.winrate", "Menu.visits", "Menu.score"),
  RULES(true, "Menu.rulesBtn"),
  TSUMEGO(true, "Menu.tsumeGoBtn"),
  PARAMETERS(true, "Menu.paramsBtn"),
  GOBAN(true, "Menu.gobanBtn"),
  SAVE(true, "Menu.saveBtn");

  /** Whether the entry needs every control; otherwise one of them is enough. */
  final boolean whole;

  final List<String> keys;

  TopBarGroup(boolean whole, String... keys) {
    this.whole = whole;
    this.keys = List.of(keys);
  }

  /** The names of the controls in the toolbar's own choice, in the current language. */
  Set<String> labels() {
    Set<String> labels = new LinkedHashSet<>();
    for (String key : keys) labels.add(TopHeaderPanel.label(key));
    return labels;
  }

  /** Whether the controls can be seen in {@code bar} (null: none), given their setting. */
  boolean shown(TopHeaderPanel bar, boolean setting) {
    return setting && (!chooses(bar) || bar.customization().shows(labels(), whole));
  }

  /**
   * The new setting {@code wanted}, after making sure that the ⚙ choice of {@code bar} does not
   * keep controls hidden that the user has just asked for.
   */
  boolean set(TopHeaderPanel bar, boolean wanted) {
    if (wanted && !shown(bar, true)) bar.customization().show(labels());
    return wanted;
  }

  /** What a click on the entry makes of its setting. */
  boolean toggled(TopHeaderPanel bar, boolean setting) {
    return set(bar, !shown(bar, setting));
  }

  /** The choice is not used while the toolbar is merged with the menu or switched off. */
  private static boolean chooses(TopHeaderPanel bar) {
    return bar != null && bar.isVisible();
  }
}
