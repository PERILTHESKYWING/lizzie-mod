package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import java.io.IOException;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether Clawd shows in the AI Coach panel. It is on unless the player turned it off, and it is
 * kept in the ui section of the config so the coach setup and the panel agree.
 */
final class ClawdSetting {
  static final String KEY = "ai-coach-clawd";
  private static final Logger LOG = LoggerFactory.getLogger(ClawdSetting.class);

  private final Supplier<Config> config;

  /** The value while there is no config, as in tests. */
  private boolean on = true;

  ClawdSetting(Supplier<Config> config) {
    this.config = config;
  }

  boolean isOn() {
    Config current = config.get();
    return current == null || current.uiConfig == null
        ? on
        : current.uiConfig.optBoolean(KEY, true);
  }

  void setOn(boolean value) {
    on = value;
    Config current = config.get();
    if (current == null || current.uiConfig == null || isOn() == value) {
      return;
    }
    current.uiConfig.put(KEY, value);
    try {
      current.save();
    } catch (IOException | RuntimeException failure) {
      LOG.warn("Failed to save whether Clawd shows in the AI Coach panel", failure);
    }
  }
}
