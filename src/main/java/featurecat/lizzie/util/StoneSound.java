package featurecat.lizzie.util;

import java.io.File;

/** The click of a stone on the board, for the windows that move stones, plates and seals. */
public final class StoneSound {
  private StoneSound() {}

  public static void play() {
    play(0);
  }

  /** The sound of a move that takes so many stones. */
  public static void play(int captured) {
    SoundMixer.shared().play("stone", path(captured));
  }

  static String path(int captured) {
    return File.separator + "sound" + File.separator + file(captured);
  }

  static String file(int captured) {
    return captured >= 3 ? "deadStoneMore.wav" : captured > 0 ? "deadStone.wav" : "Stone.wav";
  }
}
