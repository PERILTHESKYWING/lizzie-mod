package featurecat.lizzie.progress;

import java.util.Locale;

/**
 * The nine leagues, named after the nine classes of Go players in the Classic of Go (棋经, 11th
 * century), from the ninth class, "holding to clumsiness", to the first, "entering the spirit".
 */
public enum League {
  HUMBLE("守拙"),
  PLAIN("若愚"),
  FIGHTER("鬥力"),
  CLEVER("小巧"),
  THINKER("用智"),
  SUBTLE("通幽"),
  WHOLE("具體"),
  SEER("坐照"),
  SPIRIT("入神");

  /** The two characters of the class, as cut into its seal. */
  public final String seal;

  League(String seal) {
    this.seal = seal;
  }

  public League up() {
    return this == SPIRIT ? SPIRIT : values()[ordinal() + 1];
  }

  /** The league {@code steps} up from the first one. */
  public static League at(int steps) {
    return values()[Math.max(0, Math.min(values().length - 1, steps))];
  }

  public String key() {
    return "Progress.league." + name().toLowerCase(Locale.ROOT);
  }
}
