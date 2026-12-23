package featurecat.lizzie.study;

import java.util.Locale;

/**
 * A rank KataGo's human network can play as, 20 kyu to 9 dan. The rank a player studies at decides
 * what counts as a slip and what as beyond them.
 */
public record StudyRank(int index) {
  /** 20 kyu is 0, 1 kyu 19, 1 dan 20 and 9 dan 28. */
  static final int LAST = 28;

  private static final int FIRST_DAN = 20;

  /** The rank assumed before the player chose one. */
  public static final StudyRank DEFAULT = dan(1);

  public StudyRank {
    index = Math.max(0, Math.min(LAST, index));
  }

  public static StudyRank kyu(int kyu) {
    return new StudyRank(FIRST_DAN - kyu);
  }

  public static StudyRank dan(int dan) {
    return new StudyRank(FIRST_DAN - 1 + dan);
  }

  public boolean isDan() {
    return index >= FIRST_DAN;
  }

  public int number() {
    return isDan() ? index - FIRST_DAN + 1 : FIRST_DAN - index;
  }

  public boolean isStrongest() {
    return index == LAST;
  }

  public boolean isWeakest() {
    return index == 0;
  }

  /** The rank {@code steps} above this one (below for negative), within 20k to 9d. */
  public StudyRank plus(int steps) {
    return new StudyRank(index + steps);
  }

  /** "5k" or "3d", as every Go server writes it. */
  public String label() {
    return number() + (isDan() ? "d" : "k");
  }

  /** The human network's profile for this rank. */
  public String profile() {
    return "rank_" + label();
  }

  /** The rank {@link #label} wrote, or {@code fallback}. */
  public static StudyRank parse(String text, StudyRank fallback) {
    String value = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
    if (value.length() < 2) return fallback;
    int number;
    try {
      number = Integer.parseInt(value.substring(0, value.length() - 1));
    } catch (NumberFormatException e) {
      return fallback;
    }
    return switch (value.charAt(value.length() - 1)) {
      case 'k' -> number >= 1 && number <= FIRST_DAN ? kyu(number) : fallback;
      case 'd' -> number >= 1 && number <= 9 ? dan(number) : fallback;
      default -> fallback;
    };
  }
}
