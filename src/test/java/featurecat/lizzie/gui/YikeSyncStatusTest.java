package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class YikeSyncStatusTest {
  private final ResourceBundle previous = Lizzie.resourceBundle;

  @BeforeEach
  void english() {
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);
  }

  @AfterEach
  void restore() {
    Lizzie.resourceBundle = previous;
  }

  @Test
  void theSyncLineIsInTheUsersLanguage() {
    assertEquals(
        "Yike game 66304678: move 57",
        YikeSyncStatus.move(YikeUrlInfo.TYPE_UNITE_ROOM, 66304678L, 57));
    assertEquals(
        "Yike live: sync started", YikeSyncStatus.started(YikeUrlInfo.TYPE_NEW_LIVE_ROOM, 0));
    assertEquals("Sync failed: HTTP 502", YikeSyncStatus.failed("HTTP 502"));
    assertEquals("Sync stopped", YikeSyncStatus.text("stopped"));

    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.CHINA);
    assertEquals(
        "弈客对局 66304678：第 57 手", YikeSyncStatus.move(YikeUrlInfo.TYPE_UNITE_ROOM, 66304678L, 57));
  }

  @Test
  void anAnswerForTheRoomLeftBehindIsNotTheNewRoomsGame() {
    String url = "https://game-server.yikeweiqi.com/game/info?id=66304678&sgf_option=true";
    assertTrue(YikeSyncStatus.answersRoom(url, 66304678L));
    assertFalse(YikeSyncStatus.answersRoom(url, 66304999L));
    assertFalse(YikeSyncStatus.answersRoom(url, 663046L), "a room number that only starts alike");
    assertTrue(YikeSyncStatus.answersRoom("", 66304999L), "nothing to compare");
  }
}
