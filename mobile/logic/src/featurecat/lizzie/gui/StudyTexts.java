package featurecat.lizzie.gui;

import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.FormatStyle;
import java.util.Locale;
import org.teavm.jso.JSBody;

/** The desktop's words, which the page has. */
final class StudyTexts {
  private StudyTexts() {}

  static Locale locale() {
    return Locale.ENGLISH;
  }

  @JSBody(params = "key", script = "return globalThis.lizzieWords[key] || key;")
  static native String get(String key);

  static String get(String key, Object... values) {
    return MessageFormat.format(get(key), values);
  }

  /** A date the way the language writes it, with the year only if it is worth a word. */
  static String day(LocalDate date, FormatStyle style, boolean withYear) {
    return day(
        date.getYear(),
        date.getMonthValue(),
        date.getDayOfMonth(),
        style == FormatStyle.SHORT || style == FormatStyle.MEDIUM,
        withYear);
  }

  @JSBody(
      params = {"year", "month", "day", "brief", "withYear"},
      script =
          "return new Date(year, month - 1, day).toLocaleDateString('en-US', Object.assign("
              + "{month: brief ? 'short' : 'long', day: 'numeric'},"
              + " withYear ? {year: 'numeric'} : {}));")
  private static native String day(int year, int month, int day, boolean brief, boolean withYear);

  static String join(String first, String second) {
    return first + " " + second;
  }
}
