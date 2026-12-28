package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** "Open online link" with a link that is no live game. */
class OnlineLinkToRecordTest {
  private final Config previousConfig = Lizzie.config;
  private final LizzieFrame previousFrame = Lizzie.frame;
  private final Board previousBoard = Lizzie.board;
  private final boolean previousLive = LizzieFrame.urlSgf;
  private final boolean previousFromBrowser = OnlineDialog.fromBrowser;
  private final boolean previousStopped = OnlineDialog.isStoped;
  private BoardHistoryList game;
  private Frame frame;
  private Dialog dialog;
  private HttpServer server;

  @BeforeEach
  void setUp() throws Exception {
    Lizzie.config = allocate(Config.class);
    Lizzie.config.uiConfig = new JSONObject();
    Lizzie.config.readKomi = true;
    Lizzie.frame = frame = allocate(Frame.class);
    frame.said = new CompletableFuture<>();
    Lizzie.board = allocate(Board.class);
    game = new BoardHistoryList(BoardData.empty(Board.boardWidth, Board.boardHeight));
    Lizzie.board.setHistory(game);
    LizzieFrame.urlSgf = false;
    OnlineDialog.fromBrowser = false;
    dialog = allocate(Dialog.class);
    set("lblError", new JLabel());
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.start();
  }

  @AfterEach
  void restore() {
    server.stop(0);
    Lizzie.config = previousConfig;
    Lizzie.frame = previousFrame;
    Lizzie.board = previousBoard;
    LizzieFrame.urlSgf = previousLive;
    OnlineDialog.fromBrowser = previousFromBrowser;
    OnlineDialog.isStoped = previousStopped;
  }

  /** The window opens with whatever was last copied in its field, so OK often gets other text. */
  @Test
  void textThatIsNoLinkLeavesTheGameAlone() throws Exception {
    for (String text : new String[] {"", "hello world", "(;B[pd])", "ftp://a.b/c"}) {
      dialog.open = false;
      open(text);
      assertTrue(dialog.open, "the window says that the address is wrong: " + text);
      assertSame(game, Lizzie.board.getHistory());
      assertFalse(LizzieFrame.urlSgf, "nothing is followed");
    }
  }

  @Test
  void aGameThatIsFollowedGoesOnWhenTheLinkIsWrong() throws Exception {
    Field followed = OnlineDialog.class.getDeclaredField("type");
    followed.setAccessible(true);
    followed.set(dialog, 6);
    LizzieFrame.urlSgf = true;

    open("hello world");

    assertEquals(6, followed.get(dialog), "still the kind of game that is followed");
    assertTrue(LizzieFrame.urlSgf);
  }

  @Test
  void aPageThatIsNoRecordLeavesTheGameAlone() throws Exception {
    open(serve("<html><body>not here</body></html>"));
    assertTrue(frame.said.get(20, TimeUnit.SECONDS).startsWith("failed KifuLoad.failed"));
    assertSame(game, Lizzie.board.getHistory());
    assertFalse(LizzieFrame.urlSgf);
  }

  @Test
  void aRecordIsOpened() throws Exception {
    open(serve("\n(;GM[1]SZ[19]PB[一];B[pd])\n"));
    assertEquals("opened (;GM[1]SZ[19]PB[一];B[pd]) true", frame.said.get(20, TimeUnit.SECONDS));
    assertFalse(LizzieFrame.urlSgf);
  }

  private String serve(String text) {
    byte[] body = text.getBytes(StandardCharsets.UTF_8);
    server.createContext(
        "/game",
        exchange -> {
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/game";
  }

  private void open(String text) throws Exception {
    set("txtUrl", new JTextField(text));
    Method ok = OnlineDialog.class.getDeclaredMethod("applyChange");
    ok.setAccessible(true);
    SwingUtilities.invokeAndWait(
        () -> {
          try {
            ok.invoke(dialog);
          } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
          }
        });
  }

  private void set(String name, Object value) throws Exception {
    Field field = OnlineDialog.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(dialog, value);
  }

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    return (T) ((Unsafe) unsafe.get(null)).allocateInstance(type);
  }

  private static class Dialog extends OnlineDialog {
    boolean open;

    Dialog() {
      super(null);
    }

    @Override
    public void setVisible(boolean visible) {
      open = visible;
    }
  }

  private static class Frame extends LizzieFrame {
    CompletableFuture<String> said;

    @Override
    public String kifuLoadText(String key) {
      return key;
    }

    @Override
    public void failKifuLoad(String message) {
      said.complete("failed " + message);
    }

    @Override
    public boolean loadSgfString(
        String sgf, int delay, boolean readKomi, boolean reset, Runnable afterLoad) {
      said.complete("opened " + sgf + " " + readKomi);
      return true;
    }
  }
}
