package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.PlayedGame;

/** Words the drills share. */
final class PracticeTexts {
  private PracticeTexts() {}

  /**
   * Who played a game and when, such as "Honinbo Shusaku \u2013 Ito Showa, 1849"; "" if unknown.
   */
  static String game(PlayedGame game) {
    GameMetadata info = game.info();
    String black = info.blackPlayer();
    String white = info.whitePlayer();
    if (black.isEmpty() || white.isEmpty()) return "";
    String names = black + " \u2013 " + white;
    return info.year() > 0 ? names + ", " + info.year() : names;
  }
}
