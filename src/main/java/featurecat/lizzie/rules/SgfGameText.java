package featurecat.lizzie.rules;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text of one game out of an SGF file, tidied up before {@link SGFParser} reads it: only the
 * first game of a collection, with what a file that was cut off left open closed again, and with
 * the rectangles of points that SGF allows for setup stones and marks ({@code AB[aa:cc]}) written
 * out point by point.
 */
final class SgfGameText {
  private static final String LETTERS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";

  /** An opening bracket that starts a game and not a remark in the text around it. */
  private static final Pattern GAME_START =
      Pattern.compile("\\((?:\\s*;[\\s;]*(?:[A-Za-z]+\\s*\\[|[()]|$)|\\s*[A-Za-z]+\\s*\\[)");

  private static final Pattern RECTANGLE =
      Pattern.compile("\\s*([a-zA-Z])([a-zA-Z])\\s*:\\s*([a-zA-Z])([a-zA-Z])\\s*");
  private static final Pattern NEXT_LABEL =
      Pattern.compile(",(?=(?:[a-zA-Z]{2}|\\d+_\\d+)(?::|,|$))");
  // A backslash at the end of a line: the file wraps a long comment there, the text goes on.
  private static final Pattern SOFT_BREAK =
      Pattern.compile("(?<!\\\\)((?:\\\\\\\\)*+)\\\\(?:\\r\\n|\\n\\r|\\n|\\r)");
  private static final Set<String> POINT_LISTS = Set.of("AB", "AW", "AE", "TR", "SQ", "CR", "MA");
  private static final Set<String> SINGLE_VALUES =
      Set.of(
          "B", "W", "C", "N", "KM", "KO", "HA", "SZ", "PB", "PW", "RE", "DT", "RU", "AP", "CA",
          "GM", "FF", "MN", "PL", "DD", "DZ", "FIT", "LZ", "LZOP", "LZ2", "LZOP2");

  private SgfGameText() {}

  /** The first game in {@code text}, or null when there is none. */
  static String first(String text) {
    Matcher start = GAME_START.matcher(text);
    if (start.find()) return tidy(text, start.start());
    // A game copied without its opening bracket.
    String rest = text.stripLeading();
    return rest.startsWith(";") && GAME_START.matcher("(" + rest).lookingAt()
        ? tidy("(" + rest, 0)
        : null;
  }

  private static String tidy(String text, int start) {
    StringBuilder game = new StringBuilder(text.length() - start + 8);
    StringBuilder name = new StringBuilder();
    String property = "";
    int propertyStart = 0;
    int depth = 0;
    for (int i = start; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '[') {
        boolean first = name.length() > 0;
        if (first) property = name.toString().replaceAll("[a-z]", "");
        if (first && property.isEmpty()) {
          // Small letters only, as in b[aa]: some programs write every property that way.
          property = name.toString().toUpperCase(Locale.ROOT);
          game.setLength(propertyStart);
          game.append(property);
        }
        name.setLength(0);
        int end = valueEnd(text, i + 1);
        if (end < 0) {
          if ("C".equals(property)) appendValue(game, property, unfinished(text.substring(i + 1)));
          else if (first) game.setLength(propertyStart);
          break;
        }
        appendValue(game, property, text.substring(i + 1, end));
        i = end;
      } else if (c == ']') {
        // The end of a remark in square brackets inside a comment that did not escape them.
        if (name.length() > 0) game.setLength(propertyStart);
        name.setLength(0);
      } else {
        if (c == '(') depth++;
        if (c == ')' && depth == 1) {
          if (belongsToBrokenComment(text, i + 1)) continue;
          return game.append(c).toString();
        }
        if (c == ')') depth--;
        if (c == '(' || c == ')' || c == ';') {
          name.setLength(0);
        } else if (!Character.isWhitespace(c)) {
          if (name.length() == 0) propertyStart = game.length();
          name.append(c);
        }
        game.append(c);
      }
    }
    if (name.length() > 0) game.setLength(propertyStart);
    return game.append(")".repeat(depth)).toString();
  }

  private static int valueEnd(String text, int start) {
    for (int i = start; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '\\') i++;
      else if (c == ']') return i;
    }
    return -1;
  }

  /** The text of a comment that was cut off, without a last backslash that escapes nothing. */
  private static String unfinished(String value) {
    int slashes = 0;
    while (slashes < value.length() && value.charAt(value.length() - 1 - slashes) == '\\') {
      slashes++;
    }
    return slashes % 2 == 1 ? value.substring(0, value.length() - 1) : value;
  }

  private static boolean belongsToBrokenComment(String text, int from) {
    for (int i = from; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == ']' || c == ';') return true;
      if (c == '[' || c == '(' || c == ')') return false;
    }
    return false;
  }

  private static void appendValue(StringBuilder game, String property, String value) {
    Matcher corners = POINT_LISTS.contains(property) ? RECTANGLE.matcher(value) : null;
    if (corners == null || !corners.matches()) {
      game.append('[').append(SOFT_BREAK.matcher(value).replaceAll("$1")).append(']');
      return;
    }
    int x1 = LETTERS.indexOf(corners.group(1));
    int y1 = LETTERS.indexOf(corners.group(2));
    int x2 = LETTERS.indexOf(corners.group(3));
    int y2 = LETTERS.indexOf(corners.group(4));
    for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
      for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
        game.append('[').append(LETTERS.charAt(x)).append(LETTERS.charAt(y)).append(']');
      }
    }
  }

  /**
   * Whether several values of this property are kept as they stand, joined by {@code "]["}: a value
   * never holds a bare closing bracket, so they come out the same when the property is written.
   */
  static boolean keepsSeveralValues(String property) {
    return !SGFParser.isListProperty(property) && !SINGLE_VALUES.contains(property);
  }

  /** The entries of a list property; a comma inside a label's text does not start a new one. */
  static String[] entries(String values) {
    return values.indexOf(':') < 0 ? values.split(",") : NEXT_LABEL.split(values);
  }

  /** A komi as people write it: with a comma, or with the word for points after it. */
  static String plainNumber(String value) {
    return value.trim().replace(',', '.').replaceFirst("\\s*(?:目|points?)$", "");
  }

  /** A move number, or -1 when the file has something else there. */
  static int moveNumber(String value) {
    return value.trim().matches("\\d{1,6}") ? Integer.parseInt(value.trim()) : -1;
  }

  /** Both comments, or the one there is; one that already holds the other stays as it is. */
  static String join(String before, String after) {
    if (after.isBlank() || before.contains(after)) return before;
    return before.isBlank() ? after : before + "\n\n" + after;
  }
}
