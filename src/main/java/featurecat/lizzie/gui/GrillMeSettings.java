package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The switches of Grill Me, kept in the ui section of the config. The engine's hints (winrate,
 * graph and candidate moves) stay hidden unless the player asks for them; Clawd, his pop-ups on the
 * board and his roasts after a miss are on until turned off.
 */
final class GrillMeSettings {
  enum Option {
    /** Winrate, graph and candidate moves while answering. */
    HINTS("grill-me-hints", false),
    /** Clawd in the panel and on the pop-ups. */
    CLAWD(ClawdSetting.GRILL_ME_KEY, true),
    /** A pop-up on the board after each answer. */
    POPUPS("grill-me-popups", true),
    /** Cheeky lines after a miss; kind ones when off. */
    ROAST("grill-me-roast", true);

    final String key;
    final boolean fallback;

    Option(String key, boolean fallback) {
      this.key = key;
      this.fallback = fallback;
    }
  }

  private static final Logger LOG = LoggerFactory.getLogger(GrillMeSettings.class);

  private final Supplier<Config> config;
  private final ClawdSetting clawd;

  /** The values while there is no config, as in tests. */
  private final Map<Option, Boolean> values = new EnumMap<>(Option.class);

  GrillMeSettings(Supplier<Config> config) {
    this.config = config;
    this.clawd = new ClawdSetting(config, ClawdSetting.GRILL_ME_KEY);
  }

  boolean isOn(Option option) {
    if (option == Option.CLAWD) {
      return clawd.isOn();
    }
    Config current = config.get();
    if (current == null || current.uiConfig == null) {
      return values.getOrDefault(option, option.fallback);
    }
    return current.uiConfig.optBoolean(option.key, option.fallback);
  }

  void set(Option option, boolean value) {
    if (option == Option.CLAWD) {
      clawd.setOn(value);
      return;
    }
    values.put(option, value);
    Config current = config.get();
    if (current == null || current.uiConfig == null) {
      return;
    }
    if (current.uiConfig.optBoolean(option.key, option.fallback) == value
        && current.uiConfig.has(option.key)) {
      return;
    }
    current.uiConfig.put(option.key, value);
    try {
      current.save();
    } catch (IOException | RuntimeException failure) {
      LOG.warn("Failed to save the Grill Me setting {}", option.key, failure);
    }
  }

  boolean hints() {
    return isOn(Option.HINTS);
  }

  boolean popups() {
    return isOn(Option.POPUPS);
  }

  boolean roast() {
    return isOn(Option.ROAST);
  }

  /** Clawd's switch, shared by the panel's Clawd and the pop-ups. */
  ClawdSetting clawd() {
    return clawd;
  }
}
