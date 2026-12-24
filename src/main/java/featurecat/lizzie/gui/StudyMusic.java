package featurecat.lizzie.gui;

import featurecat.lizzie.music.Music;
import featurecat.lizzie.music.Tension;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.awt.KeyboardFocusManager;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The switch for the music, and what it follows: the position on the board. While the player is
 * thinking about a position whose answer is hidden, the music keeps its mood, or it would give away
 * that something is there.
 */
final class StudyMusic {
  static final String KEY = "study-music";

  private final StudySettings settings;
  private final Supplier<BoardHistoryNode> current;
  private final BooleanSupplier thinking;
  private final Music music;
  private BoardHistoryNode node;
  private int visits;

  StudyMusic(StudySettings settings, Supplier<BoardHistoryNode> current, BooleanSupplier thinking) {
    this(settings, current, thinking, new Music(StudyMusic::isInFront));
  }

  StudyMusic(
      StudySettings settings,
      Supplier<BoardHistoryNode> current,
      BooleanSupplier thinking,
      Music music) {
    this.settings = settings;
    this.current = current;
    this.thinking = thinking;
    this.music = music;
  }

  private static boolean isInFront() {
    return KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow() != null;
  }

  boolean isOn() {
    return settings.on(KEY, false);
  }

  void setOn(boolean on) {
    settings.put(KEY, on);
    node = null;
    look();
    if (!on) music.setOn(false);
  }

  /** The window was refreshed. */
  void look() {
    if (!isOn()) return;
    if (!music.isOn()) music.setOn(true);
    BoardHistoryNode now = current.get();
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
