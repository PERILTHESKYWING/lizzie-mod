package featurecat.lizzie.gui;

import featurecat.lizzie.gui.YikeApiClient.YikeLiveGame;

/** One game in a live-game picker, independent of the site it comes from. */
record LiveMatch(
    Status status,
    String title,
    String black,
    String blackCountry,
    String white,
    String whiteCountry,
    int moves,
    double blackWinrate,
    long views,
    String when,
    String result,
    boolean pinned) {

  enum Status {
    UPCOMING,
    LIVE,
    FINISHED,
    UNKNOWN
  }

  static LiveMatch of(YikeLiveGame game) {
    Status status =
        switch (game.getStatus()) {
          case 1 -> Status.UPCOMING;
          case 2 -> Status.LIVE;
          case 3 -> Status.FINISHED;
          default -> Status.UNKNOWN;
        };
    return new LiveMatch(
        status,
        text(game.getGameName()),
        text(game.getBlackName()),
        text(game.getBlackCounty()),
        text(game.getWhiteName()),
        text(game.getWhiteCounty()),
        game.getHandsCount(),
        game.getBlackWinRate(),
        game.getPersonTimes(),
        game.timeText() == null ? "" : game.timeText().trim(),
        text(game.getGameResult()),
        game.isTopFlag());
  }

  /** Whether the title, either player or a country contains {@code query} (any case). */
  boolean matches(String query) {
    if (query == null || query.isBlank()) return true;
    String q = query.trim().toLowerCase(java.util.Locale.ROOT);
    for (String field : new String[] {title, black, white, blackCountry, whiteCountry}) {
      if (field.toLowerCase(java.util.Locale.ROOT).contains(q)) return true;
    }
    return false;
  }

  boolean hasWinrate() {
    return blackWinrate >= 0 && blackWinrate <= 100;
  }

  /** Compact counts: 980, 7.3k, 1.2M. */
  static String compact(long n) {
    if (n < 1000) return Long.toString(Math.max(0, n));
    if (n < 1_000_000) return trim(n / 1000.0) + "k";
    return trim(n / 1_000_000.0) + "M";
  }

  private static String trim(double v) {
    String s = String.format(java.util.Locale.ROOT, v < 10 ? "%.1f" : "%.0f", v);
    return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
  }

  private static String text(String s) {
    return s == null || s.equals("null") ? "" : s.trim();
  }
}
