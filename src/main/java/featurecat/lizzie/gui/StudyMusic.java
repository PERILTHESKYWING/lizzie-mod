package featurecat.lizzie.gui;

import featurecat.lizzie.music.Music;
import featurecat.lizzie.music.Tension;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.awt.KeyboardFocusManager;
import java.util.function.BooleanSupplier;

/**
 * The switch for the music, and what it follows: the position on the board. While the player is
 * thinking about a position whose answer is hidden, the music keeps its mood, or it would give away
 * that something is there. With all sounds switched off there is no music either; whoever then
 * switches the music on wants to hear it, so that brings the sounds back.
 */
final class StudyMusic {
  static final String KEY = "study-music";

  private final StudyDesk desk;
  private final BooleanSupplier thinking;
  private final Music music;
  private BoardHistoryNode node;
  private int visits;

  StudyMusic(StudyDesk desk, BooleanSupplier thinking) {
    this(desk, thinking, new Music(StudyMusic::isInFront));
  }

  StudyMusic(StudyDesk desk, BooleanSupplier thinking, Music music) {
    this.desk = desk;
    this.thinking = thinking;
    this.music = music;
  }

  private static boolean isInFront() {
    return KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow() != null;
  }

  /** Whether it is to be heard. */
  boolean isOn() {
    return desk.soundOn() && desk.settings().on(KEY, false);
  }

  void setOn(boolean on) {
    desk.settings().put(KEY, on);
    if (on && !desk.soundOn()) desk.turnSoundOn();
    node = null;
    look();
  }

  /** The window was refreshed, or a switch turned. */
  void look() {
    boolean on = isOn();
    if (music.isOn() != on) music.setOn(on);
    if (!on) return;
    BoardHistoryNode now = desk.game().current();
    if (now == null || thinking.getAsBoolean()) return;
    if (now == node && now.getData().getPlayouts() == visits) return;
    node = now;
    visits = now.getData().getPlayouts();
    music.setTension(Tension.of(now));
  }

  void close() {
    music.close();
  }
}
