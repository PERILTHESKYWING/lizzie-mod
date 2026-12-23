package featurecat.lizzie.gui;

import javax.swing.JComponent;

/** One of the tools the study panel shows beside the board. All calls come on the event thread. */
interface StudyTool {
  String title();

  JComponent view();

  /** The tool is on show from now on; its view may have been shown before. */
  void opened();

  /** The tool is off show: drop questions and take its marks off the board. */
  void closed();

  /** The position on the board, or its analysis, may have changed. */
  default void boardChanged() {}

  /** A left click on a point of the board; true when the tool took it. */
  default boolean boardClicked(int x, int y) {
    return false;
  }
}
