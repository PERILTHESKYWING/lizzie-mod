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
          "(?i)[\\s_\\-\\])】]+v(?:s|ersus)?\\.?[\\s_\\-\\[(【]+"
              // not the words for a game, a match and a bout: 对局 对弈 对战 对阵 对决 对手 对抗
              + "|(?<=.)\\s*[對对](?![局弈戰战陣阵決决手抗])\\s*(?=.)");

  /** Which game of a match or a tournament it was, before the names or after them. */
  private static final String NUMBERED =
      "(?i)(?:(?:round|rd|r|game|g|board|table|match)[\\s_#.\\-]*\\d{1,3}|第\\s*\\d{1,3}\\s*[局盘盤轮輪])";

  private static final Pattern NUMBER_BEFORE = Pattern.compile("^" + NUMBERED + "(?![a-z\\d])");
  private static final Pattern NUMBER_AFTER =
      Pattern.compile("(?<=[\\s_\\-,.(\\[【])" + NUMBERED + "(?![a-z\\d]).*$");
  private static final Pattern RESULT =
      Pattern.compile(
          "(?i)[\\s_\\-(\\[]([bw]\\+(?:r(?:esign)?|t(?:ime)?|\\d{1,3}(?:\\.\\d{1,2})?))\\b");

  /** What programs write for a player nobody named. */
  private static final Pattern NOBODY =
      Pattern.compile(
          "(?i)\\s*(?:black|white|player\\s*[12ab]?|unknown|anonymous|n/?a|\\?+|-+|"
              + "(?:执|執)?[黑白](?:方|棋)?|黒|흑|백|未知|無名|无名)\\s*");

  private static final int LONGEST = 40;

  private GameNames() {}

  /** The name a record gives, "" when it only says "Black" or the like. */
  static String somebody(String name) {
    return NOBODY.matcher(name).matches() ? "" : name;
  }

  /**
   * Fills in the players when the record names neither, and the result when it has none. "Black" is
   * no name: with it every such game would be one player's.
   */
  static GameMetadata fill(GameMetadata m, String path, GameDates.Order order, LocalDate today) {
    String blackSaid = somebody(m.blackPlayer());
    String whiteSaid = somebody(m.whitePlayer());
    if (blackSaid.length() + whiteSaid.length()
        < m.blackPlayer().length() + m.whitePlayer().length()) {
      m = m.withPlayers(blackSaid, whiteSaid, m.result());
    }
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
    String black =
        tidy(NUMBER_BEFORE.matcher(tidy(name.substring(0, vs.start()))).replaceFirst(""));
    String white = tidy(NUMBER_AFTER.matcher(tidy(name.substring(vs.end()))).replaceFirst(""));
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
