package featurecat.lizzie.gui;

import org.teavm.jso.dom.html.HTMLElement;
import page.awt.Screen;

/** The phone's stand-in for the window of the boss fights: the same room, over the whole screen. */
final class BossWindow {
  private static BossWindow current;

  private final BossRoom room;
  private boolean placed;
  private boolean shown;

  BossWindow(BossRoom room) {
    this.room = room;
    room.stage().board.aimWithFinger();
  }

  /** The window that was opened. */
  static BossWindow current() {
    return current;
  }

  BossRoom room() {
    return room;
  }

  void show(Object over) {
    current = this;
    if (shown) return;
    shown = true;
    PhoneStudy.desk().page().openBosses();
  }

  /** The page has its pictures: it takes the room in. */
  void into(HTMLElement holder) {
    if (!placed) {
      holder.appendChild(room.element());
      Screen.hold(room);
    }
    placed = true;
    room.mountain();
  }

  void fit(int width, int height) {
    room.setBounds(0, 0, width, height);
    room.revalidate();
  }

  void hide() {
    if (!shown) return;
    shown = false;
    room.rest();
  }
}
