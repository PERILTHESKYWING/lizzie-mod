package featurecat.lizzie.explorer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Players' online Fox nicknames, kept by the user one player per line ("柯洁 = 星宿老仙, 另一个"). Fox files
 * a professional's tournament games under the real-name account and their online games under
 * nicknames, and does not link the two, so this list is what lets a real name fetch both.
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

  /** The accounts to import for the names typed: each name followed by its nicknames, once each. */
  public static List<String> expand(List<String> names, String text) {
    Map<String, List<String>> nicknames = parse(text);
    Set<String> accounts = new LinkedHashSet<>();
    for (String name : names) {
      accounts.add(name);
      accounts.addAll(nicknames.getOrDefault(name, List.of()));
    }
    return new ArrayList<>(accounts);
  }

  private static int indexOfAny(String s, String chars) {
    for (int i = 0; i < s.length(); i++) if (chars.indexOf(s.charAt(i)) >= 0) return i;
    return -1;
  }
}
