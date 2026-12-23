package featurecat.lizzie.gui;

import featurecat.lizzie.util.Utils;

/**
 * Everything of the study tools the main window holds: the panel beside the board and its tools.
 */
final class StudyHome {
  private final StudyDesk desk;
  private final StudyPanel panel;
  private HowHardTool howHard;

  StudyHome(StudyDesk desk) {
    this.desk = desk;
    this.panel = new StudyPanel(desk);
  }

  StudyPanel panel() {
    return panel;
  }

  StudyDesk desk() {
    return desk;
  }

  /** "How hard was it?" on the game on the board. */
  void howHard() {
    if (howHard == null) howHard = new HowHardTool(desk);
    open(howHard);
  }

  private void open(StudyTool tool) {
    if (desk.boardTaken()) {
      Utils.showMsg(StudyTexts.get("Study.boardTaken"));
      return;
    }
    desk.clearSide();
    panel.open(tool);
  }

  /** Another panel takes the column beside the board. */
  void makeRoom() {
    panel.close();
  }

  /** The window was refreshed. */
  void look() {
    panel.look();
  }

  /** A left click on the main panel; true when the tool on show took it. */
  boolean boardClicked(int screenX, int screenY) {
    return panel.boardClicked(screenX, screenY);
  }

  /** The app closes. */
  void shutDown() {
    desk.engine().close();
  }
}
