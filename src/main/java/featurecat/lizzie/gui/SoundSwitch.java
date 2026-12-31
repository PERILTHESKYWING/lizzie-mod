package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.util.Utils;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * "Play sound" in the settings, the one switch for everything the app lets be heard: the stones,
 * the countdown, the boss fights and the music. Event thread only.
 */
final class SoundSwitch {
  static final String KEY = "play-sound";
  private static final Logger LOG = LoggerFactory.getLogger(SoundSwitch.class);

  private SoundSwitch() {}

  /**
   * What the user chose; {@code Config.playSound} is off for moments, too, while moves are redone.
   */
  static boolean isOn(Config config) {
    return config == null || config.uiConfig == null || config.uiConfig.optBoolean(KEY, true);
  }

  /** Moves redone in silence that broke off halfway leave the sounds off: back to the choice. */
  static void settle(Config config) {
    config.playSound = isOn(config);
  }

  static void turn(Config config, boolean on) {
    config.playSound = on;
    config.uiConfig.put(KEY, on);
    Utils.soundSwitched(on);
    try {
      config.save();
    } catch (IOException | RuntimeException failure) {
      LOG.warn("Failed to save whether sounds are played", failure);
    }
  }
}
