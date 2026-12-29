package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import java.awt.Frame;
import java.awt.Rectangle;
import java.nio.file.Path;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WindowPlaceTest {
  @TempDir Path tmp;

  private static final Rectangle FULL = new Rectangle(-8, -8, 1936, 1056);

  @Test
  void aMaximizedWindowClosedFromTheTaskBarIsStillMaximized() {
    assertTrue(WindowPlace.isMaximized(Frame.MAXIMIZED_BOTH | Frame.ICONIFIED));
    assertFalse(WindowPlace.isMaximized(Frame.ICONIFIED));
    assertFalse(WindowPlace.isMaximized(Frame.MAXIMIZED_VERT));
  }

  @Test
  void theEdgeOfTheScreenAndAScreenToTheLeftAreKept() {
    Rectangle atTheEdge = new Rectangle(0, 0, 960, 1040);
    assertEquals(atTheEdge, WindowPlace.toKeep(Frame.MAXIMIZED_BOTH, FULL, atTheEdge));
    Rectangle leftScreen = new Rectangle(-1800, 40, 1200, 800);
    assertEquals(leftScreen, WindowPlace.toKeep(Frame.MAXIMIZED_BOTH, FULL, leftScreen));
    assertEquals(leftScreen, WindowPlace.toKeep(Frame.NORMAL, leftScreen, atTheEdge));
    assertNull(WindowPlace.toKeep(Frame.MAXIMIZED_BOTH, FULL, new Rectangle()));
  }

  @Test
  void alwaysOnTopChosenInTheMenuIsWhatTheFileDialogsPutBack() throws Exception {
    Config config = ConfigTestHelper.createForTests(tmp);
    config.uiConfig = new JSONObject();
    WindowPlace.rememberOnTop(config, true);
    assertTrue(config.mainsalwaysontop);
    WindowPlace.rememberOnTop(config, false);
    assertFalse(config.mainsalwaysontop);
    assertFalse(config.uiConfig.getBoolean("mains-always-ontop"));
  }

  @Test
  void aWindowLeftOnAnUnpluggedScreenComesBackOnOneThatIsThere() {
    JSONArray kept = new JSONArray("[7, 2500, 300, 600, 400]");
    Rectangle place = WindowPlace.saved(kept, 1);
    assertEquals(new Rectangle(2500, 300, 600, 400), place);

    Rectangle main = new Rectangle(0, 0, 1920, 1040);
    Rectangle right = new Rectangle(1920, 0, 1920, 1080);
    assertEquals(place, WindowPlace.onScreen(place, List.of(main, right)), "it stays there");
    assertTrue(main.contains(WindowPlace.onScreen(place, List.of(main))));
  }

  @Test
  void aWindowSpreadOverTwoScreensStaysSoWhileBothAreThere() {
    Rectangle main = new Rectangle(0, 0, 1920, 1080);
    Rectangle right = new Rectangle(1920, 0, 1920, 1080);
    Rectangle wide = new Rectangle(300, 100, 3000, 900);
    assertEquals(wide, WindowPlace.onScreen(wide, List.of(main, right)));
    assertTrue(main.contains(WindowPlace.onScreen(wide, List.of(main))));
  }
}
