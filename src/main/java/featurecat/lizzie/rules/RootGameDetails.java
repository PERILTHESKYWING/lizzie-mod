package featurecat.lizzie.rules;

import java.util.Map;

/** The game details that live only in the root node's SGF properties: the ranks and the event. */
public record RootGameDetails(String blackRank, String whiteRank, String event) {
  public static RootGameDetails of(Map<String, String> root) {
    return new RootGameDetails(
        SgfText.unescape(root.get("BR")),
        SgfText.unescape(root.get("WR")),
        SgfText.unescape(root.get("EV")));
  }

  /** Writes the details into the root's properties; a blank one is taken out. */
  public void writeTo(Map<String, String> root) {
    put(root, "BR", blackRank);
    put(root, "WR", whiteRank);
    put(root, "EV", event);
  }

  private static void put(Map<String, String> root, String key, String text) {
    if (text == null || text.isBlank()) {
      root.remove(key);
    } else {
      root.put(key, SgfText.escape(text.strip()));
    }
  }
}
