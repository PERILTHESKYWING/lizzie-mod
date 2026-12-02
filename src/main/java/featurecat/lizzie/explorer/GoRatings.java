package featurecat.lizzie.explorer;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The world ranking on goratings.org (Rémi Coulom's Elo ratings of professional players), read from
 * its Chinese page (names in Chinese characters, which Fox accounts use) and English page.
 */
public final class GoRatings {
  public static final String CHINESE_PAGE = "https://www.goratings.org/zh/";
  public static final String ENGLISH_PAGE = "https://www.goratings.org/en/";

  /** One ranked player. {@code name} is as goratings.org writes it in Chinese characters. */
  public record Player(
      int rank, String id, String name, String englishName, String country, int elo) {
    /** The name to look up on Fox: without "(男)"-style notes or spaces ("羅 玄" is 羅玄). */
    public String accountName() {
      return GoRatings.accountName(name);
    }
  }

  private static final Pattern ROW =
      Pattern.compile(
          "<tr><td class=\"r\">(\\d+)</td><td><a href=\"[^\"]*players/(\\d+)\\.html\">([^<]+)</a>"
              + "</td>(.*?)</tr>",
          Pattern.DOTALL);
  private static final Pattern FLAG = Pattern.compile("alt=\"([a-zA-Z]+) flag\"");
  private static final Pattern ELO = Pattern.compile("<td>(\\d+)</td>");
  private static final Pattern NOTE = Pattern.compile("[(（][^)）]*[)）]");

  private GoRatings() {}

  /**
   * The ranked players, best first. Players are matched between the two pages by their goratings
   * id; a player missing from the English page has an empty English name.
   */
  public static List<Player> parse(String chineseHtml, String englishHtml) {
    Map<String, String> english = new HashMap<>();
    if (englishHtml != null) {
      Matcher m = ROW.matcher(englishHtml);
      while (m.find()) english.put(m.group(2), text(m.group(3)));
    }
    List<Player> players = new ArrayList<>();
    if (chineseHtml == null) return players;
    Matcher m = ROW.matcher(chineseHtml);
    while (m.find()) {
      String rest = m.group(4);
      Matcher flag = FLAG.matcher(rest);
      Matcher elo = ELO.matcher(rest);
      players.add(
          new Player(
              Integer.parseInt(m.group(1)),
              m.group(2),
              text(m.group(3)),
              english.getOrDefault(m.group(2), ""),
              flag.find() ? flag.group(1).toLowerCase(java.util.Locale.ROOT) : "",
              elo.find() ? Integer.parseInt(elo.group(1)) : 0));
    }
    return players;
  }

  static String accountName(String name) {
    return NOTE.matcher(name == null ? "" : name).replaceAll("").replaceAll("\\s+", "");
  }

  /**
   * A cell's text. goratings.org writes some names with CJK compatibility characters (李 as U+F9E1,
   * 羅 as U+F90F) that look the same but match no Fox account; NFKC turns them into the usual ones.
   */
  private static String text(String html) {
    return Normalizer.normalize(unescape(html), Normalizer.Form.NFKC).trim();
  }

  private static String unescape(String html) {
    return html.replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&");
  }
}
