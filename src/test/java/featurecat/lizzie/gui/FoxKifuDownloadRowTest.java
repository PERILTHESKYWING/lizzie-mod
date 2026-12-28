package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JLabel;
import javax.swing.table.DefaultTableModel;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** Reading one game of a Fox account's list. */
class FoxKifuDownloadRowTest {
  private final ResourceBundle previousBundle = Lizzie.resourceBundle;
  private final Config previousConfig = Lizzie.config;
  private FoxKifuDownload window;

  @BeforeEach
  void setUp() throws Exception {
    Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    Unsafe allocator = (Unsafe) unsafe.get(null);
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);
    Lizzie.config = (Config) allocator.allocateInstance(Config.class);
    window = (FoxKifuDownload) allocator.allocateInstance(FoxKifuDownload.class);
    Field uid = FoxKifuDownload.class.getDeclaredField("myUid");
    uid.setAccessible(true);
    uid.set(window, "11");
  }

  @AfterEach
  void restore() {
    Lizzie.resourceBundle = previousBundle;
    Lizzie.config = previousConfig;
  }

  @Test
  void readsAGame() {
    KifuInfo game =
        window.readGame(
            new JSONObject(
                "{\"chessid\":\"900\",\"starttime\":\"2026-12-01 10:00:00\",\"blackuid\":11,"
                    + "\"whiteuid\":22,\"blacknick\":\"me\",\"whitenick\":\"you\",\"blackdan\":26,"
                    + "\"whitedan\":18,\"movenum\":201,\"winner\":1,\"point\":-1,\"rule\":0}"));
    assertEquals("900", game.chessid);
    assertEquals("9dan", game.blackRank);
    assertEquals(201, game.totalMoves);
    assertTrue(game.isWin);
    assertTrue(game.result.startsWith("Black"), game.result);
  }

  @Test
  void aGameWithMissingDetailsIsStillListed() {
    KifuInfo game = window.readGame(new JSONObject("{\"chessid\":900,\"blacknick\":\"me\"}"));
    assertEquals("900", game.chessid);
    assertEquals("me", game.blackName);
    assertEquals("", game.whiteRank);
    assertEquals(0, game.totalMoves);
  }

  /** After a name nobody has, the games of the player before stood under the new name. */
  @Test
  void aNewSearchDoesNotShowTheLastPlayersGames() throws Exception {
    DefaultTableModel games = new DefaultTableModel(new Object[][] {{"1"}, {"2"}}, new String[1]);
    Field model = FoxKifuDownload.class.getDeclaredField("model");
    model.setAccessible(true);
    model.set(window, games);
    window.lblTab = new JLabel("3/4");

    window.clearGames();

    assertEquals(0, games.getRowCount());
    assertTrue(window.lblTab.getText().equals("1/1"));
  }

  @Test
  void aRowThatIsNoGameIsLeftOut() {
    assertNull(window.readGame(null));
    assertNull(window.readGame(new JSONObject("{\"starttime\":\"2026-12-01\"}")));
  }
}
