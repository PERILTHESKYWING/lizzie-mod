package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.GetTencentRequest;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** What the Tencent window does with the answers of the site. */
class TencentKifuDownloadAnswersTest {
  private final ResourceBundle previousBundle = Lizzie.resourceBundle;
  private final Config previousConfig = Lizzie.config;
  private final LizzieFrame previousFrame = Lizzie.frame;
  private Unsafe allocator;
  private Window window;

  @BeforeEach
  void setUp() throws Exception {
    Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    allocator = (Unsafe) unsafe.get(null);
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);
    Lizzie.config = (Config) allocator.allocateInstance(Config.class);
    window = (Window) allocator.allocateInstance(Window.class);
    window.told = new ArrayList<>();
    set("paginationCursor", new FoxKifuDownload.FoxPaginationCursor());
    set("progressGlassPane", new JPanel());
    set("progressMessageLabel", new JLabel());
    set("progressBar", new JProgressBar());
  }

  @AfterEach
  void restore() {
    Lizzie.resourceBundle = previousBundle;
    Lizzie.config = previousConfig;
    Lizzie.frame = previousFrame;
  }

  /** Most games with a handicap of one have no komi; the board showed 7.5 all the same. */
  @Test
  void aGameKeepsItsKomi() throws Exception {
    Board board = (Board) allocator.allocateInstance(Board.class);
    board.komiRead = new ArrayList<>();
    Lizzie.frame = board;

    Lizzie.config.readKomi = true;
    answer("{\"result\":0,\"chess\":\"(;GM[1]SZ[19]KM[0]HA[1];B[pd])\"}");
    Lizzie.config.readKomi = false;
    answer("{\"result\":0,\"chess\":\"(;GM[1]SZ[19]KM[0]HA[1];B[pd])\"}");

    assertEquals(List.of(true, false), board.komiRead, "as set for opened games");
  }

  @Test
  void aPageThatDidNotComeCanBeAskedForAgain() throws Exception {
    var cursor = new FoxKifuDownload.FoxPaginationCursor();
    set("paginationCursor", cursor);
    cursor.beginRequest("900"); // the next page, after game 900

    answer("{\"result\":1,\"resultstr\":\"timed out\"}");

    assertEquals(1, window.told.size());
    assertTrue(cursor.shouldRequest("900"));
  }

  @Test
  void anAnswerWithoutGamesEndsTheSearch() throws Exception {
    set("isSearching", true);

    answer("{\"result\":0,\"resultstr\":\"\"}");

    assertEquals(1, window.told.size(), "said, not waited for longer");
    assertEquals(false, get("isSearching"));
  }

  /** A page of the player searched for before must not end up in the new player's list. */
  @Test
  void theAnswerToAnOlderSearchIsDropped() throws Exception {
    GetTencentRequest old = new GetTencentRequest(window);
    try {
      set("isSearching", true); // for another player, through a request of its own
      window.receiveResult(old, "{\"result\":1}");
      SwingUtilities.invokeAndWait(() -> {});
      assertEquals(0, window.told.size());
      assertEquals(true, get("isSearching"));
    } finally {
      old.shutdown();
    }
  }

  @Test
  void aNewSearchDoesNotShowTheLastPlayersGames() throws Exception {
    DefaultTableModel games = new DefaultTableModel(new Object[][] {{"1"}, {"2"}}, new String[1]);
    set("model", games);
    set("lblTab", new JLabel("3/4"));

    window.clearGames();

    assertEquals(0, games.getRowCount());
    assertTrue(((JLabel) get("lblTab")).getText().equals("1/1"));
  }

  private Object get(String name) throws Exception {
    Field field = TencentKifuDownload.class.getDeclaredField(name);
    field.setAccessible(true);
    return field.get(window);
  }

  private void answer(String json) throws Exception {
    SwingUtilities.invokeAndWait(() -> window.handleResult(json));
  }

  private void set(String name, Object value) throws Exception {
    Field field = TencentKifuDownload.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(window, value);
  }

  private static class Window extends TencentKifuDownload {
    List<String> told;

    @Override
    public void presentWindow() {}

    @Override
    void tell(String message) {
      told.add(message);
    }
  }

  private static class Board extends LizzieFrame {
    List<Boolean> komiRead;

    @Override
    public String kifuLoadText(String key) {
      return key;
    }

    @Override
    public boolean loadDownloadedSgfString(
        String sgf,
        int delay,
        boolean readKomi,
        boolean resetAnalysisWindows,
        Runnable afterLoad,
        Consumer<Boolean> completion) {
      komiRead.add(readKomi);
      return true;
    }
  }
}
