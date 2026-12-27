package featurecat.lizzie.rating;

import featurecat.lizzie.explorer.FoxNicknames;
import featurecat.lizzie.explorer.TraditionalChinese;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells who is who across game records. Names that differ only in spacing, letter case, full-width
 * letters, traditional or simplified characters, or a rank written after them ("柯潔 九段", "Ke Jie
 * (9p)") are one player. Name lists in the "real name = other names" form of {@link FoxNicknames}
 * join more: a professional's Fox real-name and online accounts, a student's nicknames on several
 * servers. Placeholder names such as "Black" or "白方" belong to nobody.
 */
public final class PlayerDirectory {
  private static final Set<String> NOBODY =
      Set.of(
          "",
          "?",
          "-",
          "b",
          "w",
          "black",
          "white",
          "黑",
          "白",
          "黑方",
          "白方",
          "黑棋",
          "白棋",
          "unknown",
          "anonymous",
          "player",
          "匿名",
          "未知",
          "棋手",
          "玩家",
          "guest");

  private static final Pattern BRACKETS = Pattern.compile("\\s*[(\\[（【［][^)\\]）】］]*[)\\]）】］]\\s*$");
  private static final Pattern CJK_RANK =
      Pattern.compile("\\s*(?:[0-9]{1,2}|[一二三四五六七八九十]{1,2})\\s*[段级級]$");
  private static final Pattern LATIN_RANK =
      Pattern.compile("(?i)[\\s_\\-]+(?:[0-9]{1,2}\\s*(?:d|k|p|dan|kyu)|pro|amateur)$");
  private static final Pattern HEAD = Pattern.compile("(?:\"([^\"]*)\"\\s*|([^=＝]*))[=＝]");
  private static final Pattern ITEM =
      Pattern.compile("\\s*(?:\"([^\"]*)\"\\s*(?=[,;，、；]|$)|([^,;，、；]+))");
  private static final Pattern SEPARATORS = Pattern.compile("[\\s.·・_\\-]+");

  private final Map<String, String> parent = new HashMap<>();
  private final Map<String, String> preferred = new java.util.LinkedHashMap<>();

  private PlayerDirectory() {}

  /**
   * A directory joining the names on each "real name = other names" line of every list.
   *
   * @param playerLists the user's own lists, other names separated by commas (names may have
   *     spaces: "Ke Jie")
   * @param foxLists Fox account lists in {@link FoxNicknames}' form (spaces separate accounts too)
   */
  public static PlayerDirectory of(List<String> playerLists, List<String> foxLists) {
    PlayerDirectory d = new PlayerDirectory();
    for (String text : playerLists) d.add(parse(text));
    for (String text : foxLists) d.add(FoxNicknames.parse(text));
    return d;
  }

  private void add(Map<String, List<String>> lines) {
    for (Map.Entry<String, List<String>> line : lines.entrySet()) {
      String head = key(line.getKey());
      if (head.isEmpty()) continue;
      preferred.putIfAbsent(head, line.getKey().trim());
      for (String other : line.getValue()) join(line.getKey(), other);
    }
  }

  /**
   * "Real name = other name, other name" lines; "#" starts a comment line. A name with a comma of
   * its own stands in quotes: "Lee, Sedol".
   */
  static Map<String, List<String>> parse(String text) {
    Map<String, List<String>> result = new java.util.LinkedHashMap<>();
    if (text == null) return result;
    for (String raw : text.split("\\R")) {
      String line = raw.trim();
      Matcher head = HEAD.matcher(line);
      if (line.startsWith("#") || !head.lookingAt()) continue;
      String name = head.group(1) == null ? head.group(2) : head.group(1);
      if (name.isBlank()) continue;
      List<String> others = result.computeIfAbsent(name.trim(), k -> new java.util.ArrayList<>());
      Matcher item = ITEM.matcher(line.substring(head.end()));
      while (item.find()) {
        String other = item.group(1) == null ? item.group(2) : item.group(1);
        if (!other.isBlank()) others.add(other.trim());
      }
    }
    return result;
  }

  /** A name as {@link #parse} reads it in one piece. */
  static String written(String name) {
    return name.matches("#.*|.*[,;，、；=＝].*") ? '"' + name.replace("\"", "") + '"' : name;
  }

  /**
   * The player a name stands for, the same for every spelling of the same player, or "" when the
   * name is a placeholder.
   */
  public String id(String name) {
    String k = key(name);
    return k.isEmpty() ? "" : find(k);
  }

  /** The real name a name list gives the player, or "" when no list names it. */
  public String preferredName(String id) {
    for (Map.Entry<String, String> e : preferred.entrySet()) {
      if (find(e.getKey()).equals(id)) return e.getValue();
    }
    return "";
  }

  /** The ids a player would have without the name lists: those of the names joined to theirs. */
  public List<String> others(String id) {
    return List.copyOf(parent.keySet()).stream().filter(k -> find(k).equals(id)).sorted().toList();
  }

  /** Makes two names the same player. */
  void join(String a, String b) {
    String ka = key(a);
    String kb = key(b);
    if (ka.isEmpty() || kb.isEmpty()) return;
    String ra = find(ka);
    String rb = find(kb);
    if (!ra.equals(rb)) parent.put(rb, ra);
  }

  private String find(String k) {
    String root = k;
    for (String up = parent.get(root); up != null; up = parent.get(root)) root = up;
    for (String n = k; !n.equals(root); ) {
      String up = parent.get(n);
      parent.put(n, root);
      n = up;
    }
    return root;
  }

  /** The comparable form of a name; "" for placeholders. */
  static String key(String name) {
    if (name == null) return "";
    String s = Normalizer.normalize(name, Normalizer.Form.NFKC).trim();
    for (String before = null; !s.equals(before); ) {
      before = s;
      s = BRACKETS.matcher(s).replaceAll("");
      s = CJK_RANK.matcher(s).replaceAll("");
      s = LATIN_RANK.matcher(s).replaceAll("").trim();
    }
    s = SEPARATORS.matcher(s).replaceAll("").toLowerCase(Locale.ROOT);
    s = TraditionalChinese.simplified(s);
    return NOBODY.contains(s) ? "" : s;
  }
}
