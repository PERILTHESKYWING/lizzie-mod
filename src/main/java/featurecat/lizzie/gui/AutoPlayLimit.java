package featurecat.lizzie.gui;

import javax.swing.AbstractButton;
import javax.swing.text.JTextComponent;

/** When the engine plays its move in an analyze-mode game: after so much time or so many visits. */
final class AutoPlayLimit {
  private AutoPlayLimit() {}

  /** Without any limit the engine only analyses: its move never comes. */
  static boolean isSet(BottomToolbar toolbar) {
    return counts(toolbar.chkAutoPlayTime, toolbar.txtAutoPlayTime)
        || counts(toolbar.chkAutoPlayPlayouts, toolbar.txtAutoPlayPlayouts)
        || counts(toolbar.chkAutoPlayFirstPlayouts, toolbar.txtAutoPlayFirstPlayouts);
  }

  /** A ticked box with nothing typed next to it, as in a new installation, is no limit. */
  private static boolean counts(AbstractButton used, JTextComponent limit) {
    if (!used.isSelected()) return false;
    try {
      return Integer.parseInt(limit.getText().replace(" ", "")) > 0;
    } catch (NumberFormatException e) {
      return false;
    }
  }
}
