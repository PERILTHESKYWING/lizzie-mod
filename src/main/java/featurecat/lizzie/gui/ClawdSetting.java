package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import java.io.IOException;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether Clawd shows in the AI Coach panel, or in Grill Me. It is on unless the player turned it
 * off, and it is kept in the ui section of the config so the setup and the panel agree. Each panel
 * has its own key, so hiding Clawd in one keeps it in the other.
 */
final class ClawdSetting {
  static final String KEY = "ai-coach-clawd";

  /** The key of Clawd in Grill Me. */
  static final String GRILL_ME_KEY = "grill-me-clawd";

  private static final Logger LOG = LoggerFactory.getLogger(ClawdSetting.class);

  private final Supplier<Config> config;
  private final String key;

  /** The value while there is no config, as in tests. */
  private boolean on = true;

  ClawdSetting(Supplier<Config> config) {
    this(config, KEY);
  }

  ClawdSetting(Supplier<Config> config, String key) {
    this.config = config;
    this.key = key;
  }

  boolean isOn() {
    Config current = config.get();
    return current == null || current.uiConfig == null
        ? on
        : current.uiConfig.optBoolean(key, true);
  }

  void setOn(boolean value) {
    on = value;
    Config current = config.get();
    if (current == null || current.uiConfig == null || isOn() == value) {
      return;
    }
    current.uiConfig.put(key, value);
    try {
      current.save();
    } catch (IOException | RuntimeException failure) {
      LOG.warn("Failed to save whether Clawd shows ({})", key, failure);
    }
  }
}
