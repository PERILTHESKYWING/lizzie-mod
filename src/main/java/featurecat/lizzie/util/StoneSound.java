package featurecat.lizzie.util;

import java.io.File;

/** The click of a stone on the board, for the windows that move stones, plates and seals. */
public final class StoneSound {
  private StoneSound() {}

  public static void play() {
    SoundMixer.shared()
        .play("stone", File.separator + "sound" + File.separator + "Stone.wav");
  }
}
