package featurecat.lizzie.gui;

import java.nio.file.Path;

/** The phone's stand-in for the names of the desktop's folders; {@link PhoneDesk} is the desk. */
final class LiveStudyDesk {
  private LiveStudyDesk() {}

  static Path folder() {
    return Path.of("/study");
  }

  static Path phoneGames() {
    return Path.of("/phone-games");
  }
}
