package featurecat.lizzie.rules;

import java.util.regex.Pattern;

/**
 * The first line of an {@code LZ}/{@code LZ2} analysis property: engine name, winrate, playouts,
 * then optional score slots and named extensions, separated by spaces. An engine name with spaces
 * in it ("Whole-game deep analysis", or an engine the user named "KataGo b18") used to be written
 * as it was, which shifted every slot after it on reading: every winrate came back as 50%, the
 * playout and score slots took each other's values, and the results looked complete but were not.
 * Names are now written without spaces, and lines written that way before are read back right.
 */
final class SgfAnalysisHeader {
  private static final Pattern PLAYOUTS = Pattern.compile("[0-9][0-9.,]*[kKmM]?");

  private SgfAnalysisHeader() {}

  /**
   * The engine name as written into the header: without spaces, and never empty, so that the
   * winrate stays in the second slot.
   */
  static String name(String engineName) {
    String name = engineName == null ? "" : engineName.replaceAll("\\s+", "");
    return name.isEmpty() ? "-" : name;
  }

  /**
   * The header's slots, with an engine name that was written with spaces joined back into the first
   * slot. A name is only joined when the winrate and playouts follow it. This is a heuristic for
   * files written before names lost their spaces: a name whose last word is a number ("Zen 7")
   * still reads as before.
   */
  static String[] tokens(String headerLine) {
    String[] tokens = headerLine == null ? new String[0] : headerLine.trim().split("\\s+");
    if (tokens.length < 4 || (isNumber(tokens[1]) && isPlayouts(tokens[2]))) return tokens;
    for (int winrate = 2; winrate + 1 < tokens.length; winrate++) {
      if (tokens[winrate].contains("=")) break;
      if (isNumber(tokens[winrate]) && isPlayouts(tokens[winrate + 1])) {
        String[] joined = new String[tokens.length - winrate + 1];
        joined[0] = String.join("", java.util.Arrays.copyOfRange(tokens, 0, winrate));
        System.arraycopy(tokens, winrate, joined, 1, tokens.length - winrate);
        return joined;
      }
    }
    return tokens;
  }

  private static boolean isNumber(String token) {
    try {
      return Double.isFinite(Double.parseDouble(token));
    } catch (NumberFormatException e) {
      return false;
    }
  }

  private static boolean isPlayouts(String token) {
    return PLAYOUTS.matcher(token).matches();
  }
}
