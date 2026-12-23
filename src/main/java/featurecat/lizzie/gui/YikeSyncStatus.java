package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import java.text.MessageFormat;
import java.util.regex.Pattern;

/** The words of the sync line in the Yike browser window, and which room an answer is for. */
final class YikeSyncStatus {
  private YikeSyncStatus() {}

  static String text(String key) {
    return Lizzie.resourceBundle.getString("YikeSync." + key);
  }

  static String started(int type, long roomId) {
    return format("started", source(type, roomId));
  }

  /** {@code hands} is negative when Yike did not say how many moves were played. */
  static String move(int type, long roomId, int hands) {
    return format("move", source(type, roomId), hands < 0 ? "?" : String.valueOf(hands));
  }

  static String failed(String reason) {
    return format("failed", reason == null ? "" : reason);
  }

  private static String source(int type, long roomId) {
    String key =
        switch (type) {
          case YikeUrlInfo.TYPE_NEW_LIVE_ROOM,
              YikeUrlInfo.TYPE_OLD_LIVE_ROOM,
              YikeUrlInfo.TYPE_OLD_LIVE_BOARD ->
              "live";
          default -> "game";
        };
    return format(key, roomId > 0 ? String.valueOf(roomId) : "").trim();
  }

  private static String format(String key, Object... args) {
    return MessageFormat.format(text(key), args);
  }

  /**
   * Whether an answer of Yike's game server belongs to the room being watched. One asked for just
   * before the user switched rooms arrives after the switch and must not be shown as the new game.
   */
  static boolean answersRoom(String url, long roomId) {
    if (url == null || url.isBlank() || roomId <= 0) return true;
    return Pattern.compile("[?&]id=" + roomId + "(&|#|$)").matcher(url).find();
  }
}
