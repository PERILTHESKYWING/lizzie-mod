package featurecat.lizzie.gui;

import featurecat.lizzie.fox.FoxLiveSession;
import featurecat.lizzie.util.Utils;
import java.util.ResourceBundle;

/**
 * Everyday buttons of the top toolbar that open features otherwise found in the menus: Re-analyse,
 * Continue analysis, Grill Me, Progress, Fights, Undo (delete), Update mod, Update AI model and
 * Theme.
 */
final class TopBarActions {
  private TopBarActions() {}

  static void addTo(TopHeaderPanel bar, ResourceBundle bundle, LizzieFrame frame) {
    bar.add(ReanalyzeGameButton.create(bundle, () -> ReanalyzeGameButton.run(frame)));
    bar.add(button(bundle, "TopBar.continueAnalysis", () -> ContinueAnalysisAction.run(frame)));
    bar.add(button(bundle, "GrillMe.button", () -> openGrillMe(frame)));
    bar.add(button(bundle, "TopBar.progress", () -> frame.study.progress()));
    bar.add(button(bundle, "TopBar.fights", () -> frame.study.bosses()));
    bar.add(button(bundle, "TopBar.undoDelete", EditUndoAction::undoForApp));
    bar.add(button(bundle, "TopBar.updateMod", () -> new ModUpdater(frame).start()));
    bar.add(button(bundle, "TopBar.updateModel", frame::updateKataGoModel));
    bar.add(button(bundle, "TopBar.theme", () -> frame.openConfigDialog2(1)));
  }

  /** Opens Grill Me, or says why not while a game runs. */
  static void openGrillMe(LizzieFrame frame) {
    if (frame.grillMePanel == null) return;
    if (frame.hasActiveHumanSlGame()) {
      Utils.showMsg(GrillMePanel.text("GrillMe.coachActive", "Finish the AI Coach game first."));
      return;
    }
    if (FoxLiveSession.rejectOrdinaryMutation() || GameEditGuard.gameFirst()) return;
    frame.grillMePanel.open();
  }

  static JFontButton button(ResourceBundle bundle, String key, Runnable action) {
    JFontButton button = new JFontButton(bundle.getString(key));
    button.setFocusable(false);
    String tip = key + ".tip";
    if (bundle.containsKey(tip)) button.setToolTipText(bundle.getString(tip));
    button.setMargin(new java.awt.Insets(0, 0, 1, 0));
    button.addActionListener(e -> action.run());
    return button;
  }
}
