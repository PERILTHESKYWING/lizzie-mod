package featurecat.lizzie.rules;

import java.util.Locale;

/**
 * A position's primary analysis as text, in the format LizzieYzy saves in SGF files (the {@code LZ}
 * property), so it can be kept outside a game record and put back later.
 */
public final class AnalysisPayloads {
  private AnalysisPayloads() {}

  /**
   * The primary analysis of {@code data} without the ownership map, or null when it has none that
   * the winrate graph could show. Playouts are written exactly.
   */
  public static String primary(BoardData data) {
    if (data == null || !data.hasDisplayablePrimaryAnalysis()) return null;
    String winrate = String.format(Locale.ENGLISH, "%.1f", 100 - data.winrate);
    String payload =
        SgfAnalysisPayloadWriter.format(data, false, winrate, Integer.toString(data.getPlayouts()));
    int ownership = payload.indexOf(" ownership");
    return ownership >= 0 ? payload.substring(0, ownership) : payload;
  }

  /** Puts a payload written by {@link #primary} back as the primary analysis of {@code target}. */
  public static void applyPrimary(BoardData target, String payload) {
    SGFParser.applyAnalysisTagOnDetachedHistory(target, "LZ", payload);
  }
}
