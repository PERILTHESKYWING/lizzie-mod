package featurecat.lizzie.gui;

import featurecat.lizzie.rating.SkillModel;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/** The words of the progress window: levels, places, dates and the strings of the bundle. */
final class ProgressTexts {
  private final ResourceBundle bundle;

  ProgressTexts(ResourceBundle bundle) {
    this.bundle = bundle;
  }

  String get(String key) {
    try {
      return bundle.getString("Progress." + key);
    } catch (MissingResourceException e) {
      return key;
    }
  }

  /** A string whose key comes from the model, with its prefix. */
  String of(String fullKey) {
    try {
      return bundle.getString(fullKey);
    } catch (MissingResourceException e) {
      return fullKey;
    }
  }

  String format(String key, Object... values) {
    return new MessageFormat(get(key), locale()).format(values);
  }

  private Locale locale() {
    Locale l = bundle.getLocale();
    return l == null || l.getLanguage().isEmpty() ? Locale.getDefault() : l;
  }

  /** "3.8 dan", "2.4 kyu", "10.6 pro". */
  String level(double level) {
    return format("level." + scale(level), number(level));
  }

  private static String scale(double level) {
    return level >= 10 ? "pro" : level >= 1 ? "dan" : "kyu";
  }

  /** From one level to another; what both share is said once: 5.7 – 4.6 kyu. */
  String range(double low, double high) {
    String from = level(low);
    String to = level(high);
    if (from.equals(to)) return from;
    return scale(low).equals(scale(high))
        ? format("level." + scale(low), number(low) + " \u2013 " + number(high))
        : from + " \u2013 " + to;
  }

  /** The number of a level alone: 3.8, or 2.4 for a kyu. */
  static String number(double level) {
    if (!Double.isFinite(level)) return "-";
    double v = level >= 1 ? level : 2 - level;
    return String.format(Locale.US, "%.1f", v);
  }

  /** The words after the number. */
  String unit(double level) {
    return get("unit." + scale(level));
  }

  /**
   * The grade as players say it, without a fraction: "3 dan", "2 kyu".
   *
   * @param grade see {@link #gradeOf}
   */
  String grade(int grade) {
    if (grade >= 10) return get(grade >= 11 ? "grade.top" : "grade.pro");
    return format("level." + scale(grade), Integer.toString(grade >= 1 ? grade : 1 - grade));
  }

  /** A rank as a record gives it, in the player's own language: 3级 is 3 kyu. */
  String rank(String declared) {
    double level = SkillModel.declared(declared);
    return level < 10 ? grade(gradeOf(level)) : declared.strip();
  }

  /** The whole grade of a level: 3.8 is 3 for 3 dan; 1 kyu is 0, 2 kyu is -1 and so on. */
  static int gradeOf(double level) {
    return level >= 1 ? (int) Math.floor(level) : 1 - (int) Math.floor(2 - level);
  }

  String games(int count) {
    return count == 1 ? get("wall.game") : format("wall.games", count);
  }

  /** Words with a number in them; for one there are words of their own under the key and "One". */
  String counted(String key, long n) {
    return n == 1 ? get(key + "One") : format(key, count(n));
  }

  /** A whole number as the language groups it: 12,480. */
  String count(long n) {
    return java.text.NumberFormat.getIntegerInstance(locale()).format(n);
  }

  static String one(double v) {
    return String.format(Locale.US, "%.1f", v);
  }

  String day(LocalDate day) {
    if (day == null) return "";
    return day.format(DateTimeFormatter.ofPattern(get("dayPattern"), locale()));
  }

  String dayAndYear(LocalDate day) {
    if (day == null) return "";
    return day.format(DateTimeFormatter.ofPattern(get("datePattern"), locale()));
  }

  /** A weekday in one letter. */
  String weekday(LocalDate day) {
    return day.getDayOfWeek().getDisplayName(TextStyle.NARROW_STANDALONE, locale());
  }

  /** A weekday by its name. */
  String dayName(LocalDate day) {
    return day.getDayOfWeek().getDisplayName(TextStyle.FULL_STANDALONE, locale());
  }

  /** Sentences one after another, with a space where the language has one. */
  String sentences(List<String> all) {
    return String.join(writesCharacters() ? "" : " ", all);
  }

  /** Things one after another, with the comma of the language. */
  String list(List<String> all) {
    String language = locale().getLanguage();
    return String.join(
        language.equals("zh") ? "\uFF0C" : language.equals("ja") ? "\u3001" : ", ", all);
  }

  /** Whether the reader's language is written in Chinese characters. */
  boolean writesCharacters() {
    return List.of("zh", "ja").contains(locale().getLanguage());
  }

  String month(YearMonth month) {
    return month.format(DateTimeFormatter.ofPattern(get("monthPattern"), locale()));
  }

  /** A month and its year with no more letters than it takes: Mar 2025. */
  String yearAndMonth(LocalDate day) {
    String pattern = get("monthPattern").replace("MMMM", "MMM");
    return day.format(DateTimeFormatter.ofPattern(pattern, locale()));
  }

  /** A month in a few letters. */
  String monthShort(YearMonth month) {
    return month.getMonth().getDisplayName(TextStyle.SHORT_STANDALONE, locale());
  }

  String monthName(YearMonth month) {
    return month.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, locale());
  }

  /** "1st", "2nd", "11th", or the place as the language writes it. */
  String place(int place) {
    String key =
        place % 100 >= 11 && place % 100 <= 13
            ? "placeTh"
            : switch (place % 10) {
              case 1 -> "placeSt";
              case 2 -> "placeNd";
              case 3 -> "placeRd";
              default -> "placeTh";
            };
    return format(key, Integer.toString(place));
  }
}
