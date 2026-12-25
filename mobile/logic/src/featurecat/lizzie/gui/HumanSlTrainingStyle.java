package featurecat.lizzie.gui;

import java.awt.Font;

/** The phone's stand-in: the browser finds the letters of every script itself. */
final class HumanSlTrainingStyle {
  private HumanSlTrainingStyle() {}

  static Font fontForText(String value, int style, int size) {
    return new Font(Font.SANS_SERIF, style, size);
  }
}
