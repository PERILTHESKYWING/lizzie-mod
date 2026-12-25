package featurecat.lizzie.explorer;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Who played, and who won, from a file's name such as "2025-03-04 Bob vs Alice B+R", for records
 * that name nobody. Only the plain way of writing two players is read: a guess would put somebody
 * into the library who does not exist.
 */
final class GameNames {
  private static final Pattern AGAINST =
      Pattern.compile(
          "(?i)[\\s_\\-\\])】]+v(?:s|ersus)?\\.?[\\s_\\-\\[(【]+|(?<=.)\\s*[對对]\\s*(?=.)");
  private static final Pattern RESULT =
      Pattern.compile(
          "(?i)[\\s_\\-(\\[]([bw]\\+(?:r(?:esign)?|t(?:ime)?|\\d{1,3}(?:\\.\\d{1,2})?))\\b");
  private static final int LONGEST = 40;

  private GameNames() {}

  /** Fills in the players when the record names neither, and the result when it has none. */
  static GameMetadata fill(GameMetadata m, String path, GameDates.Order order, LocalDate today) {
    if (!m.blackPlayer().isEmpty() || !m.whitePlayer().isEmpty()) return m;
    String name = path.substring(path.lastIndexOf('/') + 1).replaceFirst("(?i)\\.sgf$", "");
    String result = m.result();
    Matcher r = RESULT.matcher(name);
    if (r.find()) {
      if (result.isEmpty()) {
        String found = r.group(1);
        result = Character.toUpperCase(found.charAt(0)) + found.substring(1).toUpperCase();
      }
      name = name.substring(0, r.start()) + " " + name.substring(r.end());
    }
    name = GameDates.without(name, order, today);
    Matcher vs = AGAINST.matcher(name);
    if (!vs.find()) return m;
    String black = tidy(name.substring(0, vs.start()));
    String white = tidy(name.substring(vs.end()));
    if (vs.find() || !fits(black) || !fits(white)) return m;
    return m.withPlayers(black, white, result);
  }

  private static String tidy(String name) {
    return name.replaceAll("^[\\s_\\-,.()\\[\\]【】#]+|[\\s_\\-,.()\\[\\]【】#]+$", "");
  }

  private static boolean fits(String name) {
    return !name.isEmpty() && name.length() <= LONGEST && !name.matches("\\d{1,3}");
  }
}
