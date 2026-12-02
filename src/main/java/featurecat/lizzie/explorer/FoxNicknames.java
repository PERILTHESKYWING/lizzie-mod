package featurecat.lizzie.explorer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Players' other Fox accounts, kept by the user one player per line ("古力 = 星宿老仙, 另一个"). Fox files a
 * professional's tournament games under the real-name account and their online games under another
 * account. The account Fox links to a player is found without this list (see {@link
 * FoxPlayerLookup#linkedAccount}); the list is for accounts Fox does not link.
 */
public final class FoxNicknames {
  private FoxNicknames() {}

  /** Real name to nicknames; lines without "=" and lines starting with "#" are ignored. */
  public static Map<String, List<String>> parse(String text) {
    Map<String, List<String>> result = new LinkedHashMap<>();
    if (text == null) return result;
    for (String line : text.split("\\R")) {
      String l = line.trim();
      if (l.isEmpty() || l.startsWith("#")) continue;
      int eq = indexOfAny(l, "=＝");
      if (eq <= 0) continue;
      String name = l.substring(0, eq).trim();
      List<String> nicknames = result.computeIfAbsent(name, k -> new ArrayList<>());
      for (String part : l.substring(eq + 1).split("[,;，、；\\s]+")) {
        String nick = part.trim();
        if (!nick.isEmpty() && !nick.equals(name) && !nicknames.contains(nick)) nicknames.add(nick);
      }
    }
    return result;
  }

  /**
   * The accounts to import for the names typed: each name followed by its nicknames, once each. A
   * name matches its line also when one is written in traditional and the other in simplified
   * characters (申眞諝 and 申真谞).
   */
  public static List<String> expand(List<String> names, String text) {
    Map<String, List<String>> nicknames = new LinkedHashMap<>();
    for (Map.Entry<String, List<String>> e : parse(text).entrySet()) {
      nicknames
          .computeIfAbsent(TraditionalChinese.simplified(e.getKey()), k -> new ArrayList<>())
          .addAll(e.getValue());
    }
    Set<String> accounts = new LinkedHashSet<>();
    for (String name : names) {
      accounts.add(name);
      accounts.addAll(nicknames.getOrDefault(TraditionalChinese.simplified(name), List.of()));
    }
    return new ArrayList<>(accounts);
  }

  private static int indexOfAny(String s, String chars) {
    for (int i = 0; i < s.length(); i++) if (chars.indexOf(s.charAt(i)) >= 0) return i;
    return -1;
  }
}
