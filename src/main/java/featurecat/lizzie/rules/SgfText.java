package featurecat.lizzie.rules;

/** Text as it stands in an SGF property value, where {@code ]} and {@code \} are escaped. */
public final class SgfText {
  private SgfText() {}

  /** {@code text} ready to stand between the brackets of a property; null counts as empty. */
  public static String escape(String text) {
    return text == null ? "" : text.replace("\\", "\\\\").replace("]", "\\]");
  }

  /** The text a property value stands for: escapes and escaped line breaks taken out. */
  public static String unescape(String value) {
    if (value == null || value.indexOf('\\') < 0) {
      return value == null ? "" : value;
    }
    StringBuilder text = new StringBuilder(value.length());
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == '\\' && i + 1 < value.length()) {
        c = value.charAt(++i);
        if (c == '\r' || c == '\n') {
          continue;
        }
      }
      text.append(c);
    }
    return text.toString();
  }
}
