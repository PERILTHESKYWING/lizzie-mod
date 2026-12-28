package featurecat.lizzie.gui;

import javax.swing.JCheckBox;
import javax.swing.JTextField;

/**
 * When the engine plays its move in a game on its analysis: after a time, or a number of visits. A
 * limit counts only when it is ticked and has a number: the toolbar's time limit starts out ticked
 * with an empty field, and with nothing but that the engine would think for ever.
 */
final class AutoPlayLimit {
  private AutoPlayLimit() {}

  /** Gives the engine {@code seconds} a move when no limit is set. */
  static void ensure(BottomToolbar toolbar, int seconds) {
    if (isSet(toolbar.chkAutoPlayTime, toolbar.txtAutoPlayTime)
        || isSet(toolbar.chkAutoPlayPlayouts, toolbar.txtAutoPlayPlayouts)
        || isSet(toolbar.chkAutoPlayFirstPlayouts, toolbar.txtAutoPlayFirstPlayouts)) return;
    toolbar.txtAutoPlayTime.setText(String.valueOf(Math.max(1, seconds)));
    toolbar.chkAutoPlayTime.setSelected(true);
  }

  private static boolean isSet(JCheckBox ticked, JTextField number) {
    if (!ticked.isSelected()) return false;
    try {
      return Integer.parseInt(number.getText().replace(" ", "")) > 0;
    } catch (NumberFormatException notANumber) {
      return false;
    }
  }
}
