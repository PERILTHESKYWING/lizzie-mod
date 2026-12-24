package featurecat.lizzie.gui;

import java.awt.event.KeyEvent;
import javax.swing.JComponent;

/** One of the exercises of the practice window. All calls come on the event thread. */
interface Drill {
  String title();

  /** Its sign in the list, as {@link PracticeRow#paintSign} reads it. */
  String sign();

  /** What the player has reached in it, in the drill's own words, or "" before the first time. */
  String reached();

  /** The column beside the board. */
  JComponent view();

  /** The drill is on show from now on. */
  void opened();

  /** The drill is off show: stop what moves and drop questions. */
  void closed();

  /** A left click on a point of the board. */
  default void clicked(int point) {}

  /** A key; true when the drill took it. */
  default boolean typed(KeyEvent event) {
    return false;
  }
}
