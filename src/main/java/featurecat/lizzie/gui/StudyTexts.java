package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.regex.Pattern;

/** The words of the study tools in the language of the app. */
final class StudyTexts {
  private static final ResourceBundle ENGLISH =
      ResourceBundle.getBundle("l10n.DisplayStrings", Locale.ROOT);

  /** The year in a date's pattern, its era and the signs around it. */
  private static final Pattern YEAR = Pattern.compile("[,/\\s]*(G\\s*)?y+[\\u5e74\\ub144/.\\s]*");

  private StudyTexts() {}

  static Locale locale() {
    return (Lizzie.resourceBundle == null ? ENGLISH : Lizzie.resourceBundle).getLocale();
  }

  static String get(String key) {
    ResourceBundle bundle = Lizzie.resourceBundle == null ? ENGLISH : Lizzie.resourceBundle;
    try {
      return bundle.getString(key);
    } catch (MissingResourceException e) {
      return key;
    }
  }

  static String get(String key, Object... values) {
    return MessageFormat.format(get(key), values);
  }

  /** A date the way the language writes it, with the year only if it is worth a word. */
  static String day(LocalDate date, FormatStyle style, boolean withYear) {
    return day(date, style, withYear, locale());
  }

  static String day(LocalDate date, FormatStyle style, boolean withYear, Locale locale) {
    String pattern =
        DateTimeFormatterBuilder.getLocalizedDateTimePattern(
            style, null, IsoChronology.INSTANCE, locale);
    if (!withYear) pattern = YEAR.matcher(pattern).replaceAll("");
    return DateTimeFormatter.ofPattern(pattern, locale).format(date);
  }

  /** Two sentences after each other; Chinese and Japanese put no space between them. */
  static String join(String first, String second) {
    return first + (first.endsWith("\u3002") ? "" : " ") + second;
  }
}
