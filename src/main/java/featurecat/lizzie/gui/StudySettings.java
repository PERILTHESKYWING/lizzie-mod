package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.study.StudyRank;
import java.io.IOException;
import java.util.function.Supplier;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What the player told the study tools, kept in the ui section of the config. */
final class StudySettings {
  static final String RANK_KEY = "study-rank";
  private static final Logger LOG = LoggerFactory.getLogger(StudySettings.class);

  private final Supplier<Config> config;

  /** The values while there is no config, as in tests. */
  private final JSONObject loose = new JSONObject();

  StudySettings(Supplier<Config> config) {
    this.config = config;
  }

  private JSONObject values() {
    Config current = config.get();
    return current == null || current.uiConfig == null ? loose : current.uiConfig;
  }

  /** The rank the player studies at. */
  StudyRank rank() {
    return StudyRank.parse(values().optString(RANK_KEY), StudyRank.DEFAULT);
  }

  boolean rankChosen() {
    return values().has(RANK_KEY);
  }

  void setRank(StudyRank rank) {
    put(RANK_KEY, rank.label());
  }

  boolean on(String key, boolean fallback) {
    return values().optBoolean(key, fallback);
  }

  int number(String key, int fallback) {
    return values().optInt(key, fallback);
  }

  String text(String key, String fallback) {
    return values().optString(key, fallback);
  }

  void put(String key, Object value) {
    JSONObject values = values();
    if (value.equals(values.opt(key))) return;
    values.put(key, value);
    Config current = config.get();
    if (current == null || current.uiConfig != values) return;
    try {
      current.save();
    } catch (IOException | RuntimeException failure) {
      LOG.warn("Failed to save the study setting {}", key, failure);
    }
  }
}
