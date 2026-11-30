package featurecat.lizzie.fox;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A game shared from the Fox app ("Share" in a game room), such as {@code
 * https://h5.foxwq.com/yehunewshare/?roomid=..&svrtype=..&svrid=..&createtime=..&chessid=..}. A
 * link with a room can be followed live; a link with only a game id names a finished record.
 */
public record FoxShareLink(FoxWatchProtocol.RoomKey room, String chessId, String title) {
  private static final Pattern URL =
      Pattern.compile("https?://[^\\s\"'<>]*foxwq\\.com[^\\s\"'<>]*");

  public boolean live() {
    return room != null;
  }

  /** The share link in {@code text} (it may be a whole copied message), or null. */
  public static FoxShareLink find(String text) {
    if (text == null) return null;
    Matcher m = URL.matcher(text);
    while (m.find()) {
      FoxShareLink link = parse(m.group());
      if (link != null) return link;
    }
    return null;
  }

  static FoxShareLink parse(String url) {
    Map<String, String> q = query(url);
    String chess = leadingDigits(q.get("chessid"));
    String title = q.getOrDefault("title", "");
    FoxWatchProtocol.RoomKey room = null;
    try {
      int roomId = Integer.parseInt(leadingDigits(q.get("roomid")));
      int type = Integer.parseInt(leadingDigits(q.get("svrtype")));
      int id = Integer.parseInt(leadingDigits(q.get("svrid")));
      long created = Long.parseLong(leadingDigits(q.get("createtime")));
      if (roomId > 0) room = new FoxWatchProtocol.RoomKey(type, id, roomId, created);
    } catch (NumberFormatException e) {
      room = null;
    }
    if (room == null && chess.isEmpty()) return null;
    return new FoxShareLink(room, chess, title);
  }

  /**
   * The number a value starts with: chat apps glue the words after a link onto it ({@code
   * createtime=1764400000点击观看}).
   */
  private static String leadingDigits(String value) {
    if (value == null) return "";
    int end = 0;
    while (end < value.length() && value.charAt(end) >= '0' && value.charAt(end) <= '9') end++;
    return value.substring(0, end);
  }

  private static Map<String, String> query(String url) {
    Map<String, String> out = new LinkedHashMap<>();
    int start = url.indexOf('?');
    if (start < 0) return out;
    for (String part : url.substring(start + 1).split("[&#]")) {
      int eq = part.indexOf('=');
      if (eq <= 0) continue;
      String key = part.substring(0, eq).toLowerCase(java.util.Locale.ROOT);
      String value;
      try {
        value = URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8);
      } catch (IllegalArgumentException e) {
        value = part.substring(eq + 1);
      }
      out.putIfAbsent(key, value.trim());
    }
    return out;
  }
}
