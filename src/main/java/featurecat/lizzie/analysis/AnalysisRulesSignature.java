package featurecat.lizzie.analysis;

import featurecat.lizzie.Config;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The rules analysis requests are sent with, as text that is the same whenever the rules are. A
 * running analysis, whole-game session or quick analysis stops when it changes, and a result only
 * clears its stale mark when it still matches.
 *
 * <p>It used to be built from every rule setting at once (the reported KataGo rules, the startup
 * rules and the analysis rule settings), so settings that did not change the rules in use stopped
 * analysis half way: KataGo's first rules report (the same rules the request already used), or
 * making other rules the default for new games while a game with its own rules was analysed. Now it
 * follows the same choice as the request ({@code AnalysisEngine#resolveLocalAnalysisRules}).
 */
final class AnalysisRulesSignature {
  private static final String TROMP_TAYLOR = "tromp-taylor";

  private AnalysisRulesSignature() {}

  static String of(Config config) {
    if (config == null) return "";
    if (!config.analysisUseCurrentRules) return canonical(config.analysisSpecificRules);
    if (hasText(config.currentKataGoRules)) return canonical(config.currentKataGoRules);
    if (config.autoLoadKataRules && hasText(config.kataRules)) return canonical(config.kataRules);
    return TROMP_TAYLOR;
  }

  /** Rules text as KataGo would read it: JSON with its keys in order, or a lower-case name. */
  static String canonical(String rules) {
    String text = rules == null ? "" : rules.trim();
    if (text.startsWith("=")) text = text.substring(1).trim();
    if (text.isEmpty()) return TROMP_TAYLOR;
    if (!text.startsWith("{")) return text.toLowerCase(Locale.ROOT);
    try {
      return sorted(new JSONObject(text).toMap()).toString();
    } catch (JSONException notJson) {
      return text;
    }
  }

  private static Map<String, Object> sorted(Map<String, Object> map) {
    Map<String, Object> sorted = new TreeMap<>();
    for (Map.Entry<String, Object> entry : map.entrySet()) {
      Object value = entry.getValue();
      if (value instanceof Map<?, ?> nested) {
        @SuppressWarnings("unchecked")
        Map<String, Object> inner = (Map<String, Object>) nested;
        value = sorted(inner);
      }
      sorted.put(entry.getKey(), value);
    }
    return sorted;
  }

  private static boolean hasText(String text) {
    if (text == null) return false;
    String trimmed = text.trim();
    if (trimmed.startsWith("=")) trimmed = trimmed.substring(1).trim();
    return !trimmed.isEmpty();
  }
}
