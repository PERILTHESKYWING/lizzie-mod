package featurecat.lizzie.explorer;

import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the day a game was played from the ways people write one: "2025-03-04", "20250304",
 * "4.3.2025", "Mar 4th, 2025", "2025年3月4日", "250304", a folder "2025/03" with a file "04 vs Bob",
 * or the time a server put into its game number. Records often have no date, or the day on which
 * somebody typed them in, while the player wrote the right one into the file's name.
 */
public final class GameDates {
  /** Which part comes first when a date is all figures. */
  public enum Order {
    YMD,
    DMY,
    MDY
  }

  /**
   * A date that was found.
   *
   * @param day the day, or null when only the year or the month is named
   * @param text the date as a record has it, "2025-03-04", "2025-03" or "2025"
   * @param sure nobody writes these figures and means something else
   */
  record Found(LocalDate day, String text, boolean sure) {
    static Found of(LocalDate day, boolean sure) {
      return day == null ? null : new Found(day, day.toString(), sure);
    }
  }

  private static final String MONTH =
      "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?"
          + "|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?![a-z])";
  private static final String GAP = "[\\s\\-_./,']*";
  private static final String DAY = "(\\d{1,2})(?:st|nd|rd|th)?";

  /** Two figures are no year when they are half of a board's size, as in "jan 9 19x19". */
  private static final String YEAR = "(\\d{4}(?!\\d)|\\d{2}(?![\\da-z×*路道]))";

  /** With the same sign twice: "2024 2-1" is a year and a score. */
  private static final Pattern YEAR_FIRST =
      Pattern.compile("(?<!\\d)(\\d{4})\\s?([-./_])\\s?(\\d{1,2})\\s?\\2\\s?(\\d{1,2})(?!\\d)");

  private static final Pattern YEAR_FIRST_APART =
      Pattern.compile("(?<!\\d)(\\d{4})[ ,]\\s?(\\d{2})[ ,]\\s?(\\d{2})(?!\\d)");

  /** A folder for the month: "2025-03/04 Bob". */
  private static final Pattern MONTH_FOLDER =
      Pattern.compile("(?<!\\d)(\\d{4})[-._](\\d{2})/(\\d{2})(?!\\d)");

  private static final Pattern CHARACTERS =
      Pattern.compile(
          "(?<!\\d)(\\d{4}|\\d{2})\\s*[年년][\\s/_-]*(\\d{1,2})\\s*[月월][\\s/_-]*(\\d{1,2})(?!\\d)");
  private static final Pattern ERA =
      Pattern.compile(
          "(令和|平成|昭和|民國|民国)\\s*(\\d{1,3}|元)\\s*年\\s*(\\d{1,2})\\s*月\\s*(\\d{1,2})(?!\\d)");
  private static final Pattern EIGHT =
      Pattern.compile("(?<!\\d)(\\d{2})(\\d{2})(\\d{2})(\\d{2})(?:\\d{4}|\\d{6})?(?!\\d)");
  private static final Pattern DAY_MONTH_YEAR =
      Pattern.compile("(?<![\\da-z])" + DAY + GAP + MONTH + GAP + YEAR);
  private static final Pattern MONTH_DAY_YEAR =
      Pattern.compile("(?<![a-z])" + MONTH + GAP + DAY + "[\\s\\-_./,']+" + YEAR);
  private static final Pattern YEAR_MONTH_DAY =
      Pattern.compile("(?<!\\d)(\\d{4})" + GAP + MONTH + GAP + DAY + "(?!\\d)");
  private static final Pattern YEAR_LAST =
      Pattern.compile("(?<!\\d)(\\d{1,2})([-./_])(\\d{1,2})\\2(\\d{4})(?!\\d)");
  private static final Pattern YEAR_LAST_APART =
      Pattern.compile("(?<!\\d)(\\d{2})( )(\\d{2}) (\\d{4})(?!\\d)");
  private static final Pattern SHORT =
      Pattern.compile("(?<![\\d.])(\\d{1,2})([-./_])(\\d{1,2})\\2(\\d{2})(?![\\d])");
  private static final Pattern SIX = Pattern.compile("(?<!\\d)(\\d{2})(\\d{2})(\\d{2})(?!\\d)");

  /** Seconds since 1970, alone, with milliseconds, or with what Fox puts behind them. */
  private static final Pattern CLOCK = Pattern.compile("(?<!\\d)(1\\d{9})(\\d{9}|\\d{3})?(?!\\d)");

  private static final Pattern MONTH_DAY_CHARACTERS =
      Pattern.compile("(?<!\\d)(\\d{1,2})\\s*[月월]\\s*(\\d{1,2})\\s*[日号號일]");
  private static final Pattern MONTH_DAY =
      Pattern.compile("(?<![a-z])" + MONTH + GAP + DAY + "(?!\\d)");
  private static final Pattern DAY_MONTH = Pattern.compile("(?<![\\da-z])" + DAY + GAP + MONTH);
  private static final Pattern TWO =
      Pattern.compile("(?<![\\d.+])(\\d{1,2})[-./_](\\d{1,2})(?![\\d])");
  private static final Pattern FOUR = Pattern.compile("(?<!\\d)(\\d{2})(\\d{2})(?!\\d)");
  private static final Pattern YEAR_MONTH =
      Pattern.compile(
          "(?<!\\d)((?:1[5-9]|20)\\d{2})"
              + "(?:\\s?[-._]\\s?(\\d{2})(?!\\d|\\s?[-./_]\\s?\\d)|/(\\d{2})(?=/)"
              + "|\\s?[年년]\\s?(\\d{1,2})\\s?[月월])");
  private static final Pattern YEAR_ALONE = Pattern.compile("(?<!\\d)((?:1[5-9]|20)\\d{2})(?!\\d)");

  /** After two figures: they say how something ended, not when. */
  private static final Pattern ENDING =
      Pattern.compile("\\s*(?:(?:win|won|loss|lost|lose|score|up|down)(?![a-z])|[胜勝负負败敗승패])");

  /** Where the month comes first, and where the year does. */
  private static final Set<String> MONTH_FIRST = Set.of("US", "PH", "CA");

  private static final Set<String> YEAR_LEADS =
      Set.of("CN", "TW", "HK", "MO", "JP", "KR", "SG", "HU", "LT", "MN", "SE");

  private GameDates() {}

  /**
   * The date to store with a game.
   *
   * @param recorded what the record says itself (DT)
   * @param path the file's name, with the folders it was picked with in front, "/" between them
   * @param touched the day the file was last written, or null
   * @return a day as "2025-03-04", or as much as is known, or ""
   */
  public static String of(
      String recorded, String path, Order order, LocalDate today, LocalDate touched) {
    String said = recorded == null ? "" : recorded.trim();
    String[] parts = path(path);
    String name = parts[parts.length - 1];
    Found own = said.isEmpty() ? null : full(plain(said), order, today);
    Found named = full(name, order, today);
    if (own != null) {
      // both ways to get it wrong, downloading it and typing it in, come after the game
      boolean earlier =
          named != null && named.sure && ChronoUnit.DAYS.between(named.day, own.day) > 1;
      if (earlier) return named.text;
      return said.startsWith(own.text) ? said : own.text;
    }
    if (!within(named, said)) named = null;
    if (named == null) named = inFolders(parts, order, today, touched);
    if (named != null && named.day != null && within(named, said)) return named.text;
    if (!said.isEmpty()) return said;
    return named == null ? "" : named.text;
  }

  /**
   * Whether a day goes with the year, or the month, that a record has of its date: it is in there,
   * or it is surely the day of a game that was typed in later.
   */
  private static boolean within(Found f, String said) {
    if (f == null || f.day == null) return true;
    String plain = plain(said);
    String part = yearAndMonth(plain);
    if (part == null) {
      Matcher year = YEAR_ALONE.matcher(plain);
      if (!year.find()) return true;
      part = year.group(1);
    }
    return f.text.startsWith(part) || f.sure && f.text.compareTo(part) < 0;
  }

  /** The day a player wrote in a field, or null. */
  public static LocalDate typed(String text, Order order, LocalDate today) {
    String plain = plain(text).trim().replaceAll("(?<=\\d)[\\s,]+(?=\\d)", "-");
    Found f = full(plain, order, today);
    if (f == null) f = yearless(plain, today);
    return f == null ? null : f.day;
  }

  /** The day a text names, or null. */
  public static LocalDate day(String text, Order order, LocalDate today) {
    Found f = text == null ? null : full(plain(text), order, today);
    return f == null ? null : f.day;
  }

  /** Whether a date begins the way every other part of the app reads it, "2025-03-04". */
  static boolean isPlain(String date) {
    return date.matches("\\d{4}-\\d{2}-\\d{2}(?!\\d).*");
  }

  /** {@code name} without the date in it, to read the rest of it. */
  static String without(String name, Order order, LocalDate today) {
    String plain = plain(name);
    int[] at = new int[2];
    if (find(plain, order, today, at) == null) return name;
    String of = plain.length() == name.length() ? name : plain;
    return of.substring(0, at[0]) + " " + of.substring(at[1]);
  }

  /**
   * How the names of one import write their dates: most of them can be read in one way only, and
   * that settles the others.
   *
   * @param country what is usual there decides when the names do not
   */
  public static Order order(Collection<String> names, LocalDate today, String country) {
    int[] fits = new int[Order.values().length];
    boolean solid = false;
    for (String name : names) {
      String[] parts = path(name);
      String last = parts[parts.length - 1];
      for (Order o : Order.values()) if (strictly(last, o, today)) fits[o.ordinal()]++;
      solid |= SIX.matcher(last).find() && strictly(last, Order.YMD, today);
    }
    String where = country == null ? "" : country.toUpperCase(Locale.ROOT);
    List<Order> usual =
        MONTH_FIRST.contains(where) && !solid
            ? List.of(Order.MDY, Order.YMD, Order.DMY)
            : YEAR_LEADS.contains(where) || solid // six figures in a row begin with the year
                ? List.of(Order.YMD, Order.DMY, Order.MDY)
                : List.of(Order.DMY, Order.YMD, Order.MDY);
    Order best = usual.get(0);
    for (Order o : usual) if (fits[o.ordinal()] > fits[best.ordinal()]) best = o;
    return best;
  }

  /** The country the computer is set to; the app's own language says nothing about it. */
  public static String country() {
    return System.getProperty("user.country", "");
  }

  // ---- reading

  private static String[] path(String path) {
    String p = path == null ? "" : path.replace('\\', '/').replace('!', '/');
    int number = p.lastIndexOf('#');
    if (number > p.length() - 7 && number > 0 && p.substring(number + 1).matches("\\d+")) {
      p = p.substring(0, number); // the third game of a file
    }
    if (p.toLowerCase(Locale.ROOT).endsWith(".sgf")) p = p.substring(0, p.length() - 4);
    String[] parts = p.split("/+");
    for (int i = 0; i < parts.length; i++) parts[i] = plain(parts[i]);
    return parts.length == 0 ? new String[] {""} : parts;
  }

  private static final String NUMERALS = "〇一二三四五六七八九";

  /** Small letters, plain figures, and written numbers as figures. */
  private static String plain(String text) {
    String t = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    if (t.indexOf('月') < 0) return t;
    Matcher m = Pattern.compile("[〇零○一二三四五六七八九十]+(?=\\s*[年月日号號])").matcher(t);
    return m.replaceAll(found -> number(found.group()));
  }

  private static String number(String written) {
    String w = written.replace('零', '〇').replace('○', '〇');
    int ten = w.indexOf('十');
    if (ten < 0) {
      StringBuilder digits = new StringBuilder();
      for (char c : w.toCharArray()) digits.append(NUMERALS.indexOf(c));
      return digits.toString();
    }
    int tens = ten == 0 ? 1 : NUMERALS.indexOf(w.charAt(ten - 1));
    int ones = ten == w.length() - 1 ? 0 : NUMERALS.indexOf(w.charAt(ten + 1));
    return Integer.toString(10 * tens + ones);
  }

  private static Found full(String text, Order order, LocalDate today) {
    return find(text, order, today, new int[2]);
  }

  /** What a pattern found makes of its figures; null when they are no day. */
  private interface Reading {
    LocalDate day(Matcher m);
  }

  /**
   * @param at gets where the date begins and ends
   */
  private static Found find(String t, Order order, LocalDate today, int[] at) {
    Found f = first(YEAR_FIRST, t, at, true, m -> date(m, 1, 3, 4, today));
    if (f == null) f = first(CHARACTERS, t, at, true, m -> date(m, 1, 2, 3, today));
    if (f == null) f = first(ERA, t, at, true, m -> era(m, today));
    if (f == null) {
      f =
          first(
              EIGHT, t, at, true, m -> day(m.group(1) + m.group(2), m.group(3), m.group(4), today));
    }
    if (f == null) {
      f =
          first(
              DAY_MONTH_YEAR,
              t,
              at,
              m -> m.group(3).length() == 4,
              m -> day(m.group(3), month(m.group(2)), m.group(1), today));
    }
    if (f == null) {
      f =
          first(
              MONTH_DAY_YEAR,
              t,
              at,
              m -> m.group(3).length() == 4,
              m -> day(m.group(3), month(m.group(1)), m.group(2), today));
    }
    if (f == null) {
      f =
          first(
              YEAR_MONTH_DAY,
              t,
              at,
              true,
              m -> day(m.group(1), month(m.group(2)), m.group(3), today));
    }
    if (f == null) {
      f =
          first(
              YEAR_LAST,
              t,
              at,
              true,
              m -> yearLast(m.group(1), m.group(3), m.group(4), order, today));
    }
    if (f == null) {
      f = first(YEAR_FIRST_APART, t, at, false, m -> date(m, 1, 2, 3, today));
    }
    if (f == null) {
      f =
          first(
              YEAR_LAST_APART,
              t,
              at,
              false,
              m -> yearLast(m.group(1), m.group(3), m.group(4), order, today));
    }
    if (f == null) f = first(CLOCK, t, at, false, m -> clock(m, today));
    if (f == null) {
      f =
          first(
              EIGHT,
              t,
              at,
              false,
              m -> yearLast(m.group(1), m.group(2), m.group(3) + m.group(4), order, today));
    }
    if (f == null) {
      f =
          first(
              SHORT, t, at, false, m -> figures(m.group(1), m.group(3), m.group(4), order, today));
    }
    if (f == null) {
      f = first(SIX, t, at, false, m -> figures(m.group(1), m.group(2), m.group(3), order, today));
    }
    return f;
  }

  private static Found first(Pattern p, String t, int[] at, boolean sure, Reading reading) {
    return first(p, t, at, m -> sure, reading);
  }

  private static Found first(
      Pattern p, String t, int[] at, Predicate<Matcher> sure, Reading reading) {
    Matcher m = p.matcher(t);
    int from = 0;
    while (from <= t.length() && m.find(from)) {
      LocalDate day = reading.day(m);
      if (day != null) {
        at[0] = m.start();
        at[1] = m.end();
        return Found.of(day, sure.test(m));
      }
      from = m.start() + 1;
    }
    return null;
  }

  /** Whether the figures of a name are a day when read in this order and no other. */
  private static boolean strictly(String t, Order o, LocalDate today) {
    int[] at = new int[2];
    if (first(YEAR_FIRST, t, at, true, m -> date(m, 1, 3, 4, today)) != null) return false;
    for (Pattern p : List.of(YEAR_LAST, YEAR_LAST_APART, SHORT)) {
      Matcher m = p.matcher(t);
      if (m.find()) return exactly(m.group(1), m.group(3), m.group(4), o, today) != null;
    }
    Matcher m = SIX.matcher(t);
    return m.find() && exactly(m.group(1), m.group(2), m.group(3), o, today) != null;
  }

  private static LocalDate date(Matcher m, int year, int month, int day, LocalDate today) {
    return day(m.group(year), m.group(month), m.group(day), today);
  }

  private static LocalDate exactly(String a, String b, String c, Order o, LocalDate today) {
    return switch (o) {
      case YMD -> c.length() == 4 ? null : day(a, b, c, today);
      case DMY -> day(c, b, a, today);
      case MDY -> day(c, a, b, today);
    };
  }

  private static LocalDate yearLast(String a, String b, String year, Order order, LocalDate today) {
    Order first = order == Order.MDY ? Order.MDY : Order.DMY;
    LocalDate day = exactly(a, b, year, first, today);
    return day != null
        ? day
        : exactly(a, b, year, first == Order.MDY ? Order.DMY : Order.MDY, today);
  }

  private static LocalDate figures(String a, String b, String c, Order order, LocalDate today) {
    LocalDate day = exactly(a, b, c, order, today);
    for (Order o : Order.values()) if (day == null) day = exactly(a, b, c, o, today);
    return day;
  }

  private static LocalDate era(Matcher m, LocalDate today) {
    int first =
        switch (m.group(1)) {
          case "令和" -> 2019;
          case "平成" -> 1989;
          case "昭和" -> 1926;
          default -> 1912;
        };
    int n = m.group(2).equals("元") ? 1 : Integer.parseInt(m.group(2));
    return day(Integer.toString(first + n - 1), m.group(3), m.group(4), today);
  }

  private static LocalDate clock(Matcher m, LocalDate today) {
    Instant at = Instant.ofEpochSecond(Long.parseLong(m.group(1)));
    boolean fox = m.group(2) != null && m.group(2).length() == 9;
    LocalDate day =
        LocalDate.ofInstant(at, fox ? ZoneId.of("Asia/Shanghai") : ZoneId.systemDefault());
    return day.isAfter(today.plusDays(1)) ? null : day;
  }

  private static String month(String name) {
    return Integer.toString(
        List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
                .indexOf(name.substring(0, 3))
            + 1);
  }

  /** The day of these figures, or null when there is none or it has not come yet. */
  private static LocalDate day(String year, String month, String day, LocalDate today) {
    int y = Integer.parseInt(year);
    if (year.length() <= 2) {
      y += 2000;
      if (y > today.getYear() + 1) y -= 100;
      if (y < 1940) return null;
    }
    if (y > today.getYear() + 400) y -= 543; // counted from the Buddha
    if (y < 1000) return null;
    try {
      LocalDate d = LocalDate.of(y, Integer.parseInt(month), Integer.parseInt(day));
      // somewhere it is tomorrow already
      return d.isAfter(today.plusDays(1)) ? null : d;
    } catch (DateTimeException e) {
      return null;
    }
  }

  // ---- with the folders

  /** What the name leaves out may be in the names of the folders around it. */
  private static Found inFolders(String[] parts, Order order, LocalDate today, LocalDate touched) {
    String name = parts[parts.length - 1];
    String path = String.join("/", parts);
    int[] at = new int[2];
    Found f = first(YEAR_FIRST, path, at, false, m -> date(m, 1, 3, 4, today));
    if (f == null) f = first(MONTH_FOLDER, path, at, false, m -> date(m, 1, 2, 3, today));
    if (f == null) f = first(CHARACTERS, path, at, false, m -> date(m, 1, 2, 3, today));
    if (f == null) {
      f =
          first(
              YEAR_MONTH_DAY,
              path,
              at,
              false,
              m -> day(m.group(1), month(m.group(2)), m.group(3), today));
    }
    if (f != null) return f;
    String year = null;
    for (int i = parts.length - 1; i >= 0 && year == null; i--) {
      Matcher m = YEAR_ALONE.matcher(parts[i]);
      if (m.find() && Integer.parseInt(m.group(1)) <= today.getYear()) year = m.group(1);
    }
    if (year != null) {
      String y = year;
      f = first(MONTH_DAY_CHARACTERS, name, at, false, m -> day(y, m.group(1), m.group(2), today));
      if (f == null) {
        f = first(MONTH_DAY, name, at, false, m -> day(y, month(m.group(1)), m.group(2), today));
      }
      if (f == null) {
        f = first(DAY_MONTH, name, at, false, m -> day(y, month(m.group(2)), m.group(1), today));
      }
      if (f == null) f = first(TWO, name, at, false, m -> two(m, name, y, order, today));
      if (f == null) f = first(FOUR, name, at, false, m -> two(m, name, y, order, today));
    }
    if (f == null && touched != null) f = yearless(name, touched);
    if (f != null) return f;
    String month = yearAndMonth(path);
    if (month != null && Integer.parseInt(month.substring(0, 4)) <= today.getYear()) {
      return new Found(null, month, false);
    }
    return year == null ? null : new Found(null, year, false);
  }

  /** "2025-03" when a text names a month of a year, or null. */
  private static String yearAndMonth(String t) {
    Matcher m = YEAR_MONTH.matcher(t);
    while (m.find()) {
      String month = m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
      int n = Integer.parseInt(month);
      if (n >= 1 && n <= 12) return m.group(1) + "-" + (n < 10 ? "0" : "") + n;
    }
    return null;
  }

  /**
   * A month and a day without the year. They stand at the front of the name, or have a nought in
   * front: "game 12-13" and "2-1 win" are something else.
   */
  private static LocalDate two(Matcher m, String name, String year, Order order, LocalDate today) {
    boolean front = name.substring(0, m.start()).chars().noneMatch(Character::isLetterOrDigit);
    boolean nought = m.group(1).startsWith("0") || m.group(2).startsWith("0");
    if (!front && !nought) return null;
    if (ENDING.matcher(name).region(m.end(), name.length()).lookingAt()) return null;
    LocalDate monthFirst = day(year, m.group(1), m.group(2), today);
    LocalDate dayFirst = day(year, m.group(2), m.group(1), today);
    if (order == Order.DMY) return dayFirst != null ? dayFirst : monthFirst;
    return monthFirst != null ? monthFirst : dayFirst;
  }

  /** A month and a day alone: the last such day until {@code until}. */
  private static Found yearless(String t, LocalDate until) {
    int[] at = new int[2];
    Found f = first(MONTH_DAY_CHARACTERS, t, at, false, m -> last(m.group(1), m.group(2), until));
    if (f == null) {
      f = first(MONTH_DAY, t, at, false, m -> last(month(m.group(1)), m.group(2), until));
    }
    if (f == null) {
      f = first(DAY_MONTH, t, at, false, m -> last(month(m.group(2)), m.group(1), until));
    }
    return f;
  }

  private static LocalDate last(String month, String day, LocalDate until) {
    for (int back = 0; back < 5; back++) {
      LocalDate d = day(Integer.toString(until.getYear() - back), month, day, until);
      if (d != null && !d.isAfter(until)) return d;
    }
    return null;
  }
}
