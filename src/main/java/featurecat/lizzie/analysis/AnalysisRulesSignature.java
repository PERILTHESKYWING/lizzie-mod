package featurecat.lizzie.analysis;

import featurecat.lizzie.Config;
import java.util.Locale;
import java.util.TreeMap;

/**
 * The rules analysis requests are sent with, as text that is the same whenever the rules are. A
 * running analysis, whole-game session or quick analysis stops when it changes, and a result only
 * clears its stale mark when it still matches.
 *
 * <p>It used to be built from every rule setting at once (the reported KataGo rules, the startup
 * rules and the analysis rule settings), so settings that did not change the rules in use stopped
 * analysis half way: KataGo's first rules report (the same rules the request already used), or
 * making other rules the default for new games while a game with its own rules was analysed. Now it
 * follows the same choice as the request ({@code AnalysisEngine#resolveLocalAnalysisRules}), and
 * compares rules as {@link KataGoRules}.
 */
public final class AnalysisRulesSignature {
  private static final String TROMP_TAYLOR = "tromp-taylor";

  private AnalysisRulesSignature() {}

  public static String of(Config config) {
    if (config == null) return "";
    if (!config.analysisUseCurrentRules) return canonical(config.analysisSpecificRules);
    if (hasText(config.currentKataGoRules)) return canonical(config.currentKataGoRules);
    if (config.autoLoadKataRules && hasText(config.kataRules)) return canonical(config.kataRules);
    return canonical(TROMP_TAYLOR);
  }

  /**
   * The rules a text names, so that a name ("tromp-taylor", "chinese") and KataGo's JSON for the
   * same rules, in any key order, read the same; text that is no rules stays as it is.
   */
  static String canonical(String rules) {
    String text = rules == null ? "" : rules.trim();
    if (!hasText(text)) text = TROMP_TAYLOR;
    return KataGoRules.parse(text)
        .map(parsed -> new TreeMap<>(parsed.toJson().toMap()).toString())
        .orElse(text.toLowerCase(Locale.ROOT));
  }

  private static boolean hasText(String text) {
    if (text == null) return false;
    String trimmed = text.trim();
    if (trimmed.startsWith("=")) trimmed = trimmed.substring(1).trim();
    return !trimmed.isEmpty();
  }
}
