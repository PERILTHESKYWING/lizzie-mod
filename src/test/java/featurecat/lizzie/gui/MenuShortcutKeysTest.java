package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import javax.swing.JLabel;
import org.junit.jupiter.api.Test;

/** The key a menu shows is the key that does it, in every language. */
class MenuShortcutKeysTest {
  private static final String[] BUNDLES = {
    "", "_en_US", "_ja_JP", "_ko", "_th_TH", "_zh_CN", "_zh_HK", "_zh_TW"
  };

  private static Properties bundle(String suffix) throws IOException {
    Properties texts = new Properties();
    try (Reader in =
        new InputStreamReader(
            MenuShortcutKeysTest.class.getResourceAsStream(
                "/l10n/DisplayStrings" + suffix + ".properties"),
            StandardCharsets.UTF_8)) {
      texts.load(in);
    }
    return texts;
  }

  private static void shows(String key, String shortcut) throws IOException {
    for (String suffix : BUNDLES)
      assertEquals(
          shortcut, MenuShortcutHint.split(bundle(suffix).getProperty(key)).hint(), key + suffix);
  }

  @Test
  void menusShowTheKeysThatInputListensTo() throws IOException {
    // Both only while an engine game runs: InputSubboard has the keys then, not Input.
    shows("Menu.breakEngineGame", "Alt+R");
    shows("Menu.pauseEngineGame", "Alt+T");
    shows("Menu.independentMainBoard", null);
    shows("Menu.independentMainBoard2", "Alt+Q");
    shows("Menu.independentSubBoard", "Alt+A");
    shows("Menu.showAllMoveNumberInBranch", "Ctrl+M");
  }

  @Test
  void theKeySheetNamesWhatHAndYAndEDo() throws IOException {
    for (String suffix : BUNDLES) {
      Properties texts = bundle(suffix);
      // Y is the hawk eye alone, E the GTP console (its name is in the text in every language).
      assertTrue(texts.getProperty("LizzieFrame.commands.keyHandY").matches("(?i)h\\|.+"), suffix);
      if (!suffix.startsWith("_zh"))
        assertTrue(
            texts.getProperty("LizzieFrame.commands.keyE").matches("(?i)e\\|.*gtp.*"), suffix);
    }
  }

  @Test
  void newGameKeysAreNotSwappedInJapanese() throws IOException {
    Properties texts = bundle("_ja_JP");
    assertEquals(
        "Alt+N", MenuShortcutHint.split(texts.getProperty("Menu.newAnalyzeModeGame")).hint());
    assertEquals("N", MenuShortcutHint.split(texts.getProperty("Menu.newGenmoveGame")).hint());
  }

  @Test
  void altQGivesTheMainWindowItsBoardBack() throws Exception {
    Config config = Lizzie.config;
    LizzieFrame frame = Lizzie.frame;
    try {
      Lizzie.config = allocate(FloatBoardConfig.class);
      Lizzie.config.isShowingIndependentMain = true;
      Lizzie.frame = allocate(BoardWindowFrame.class);
      for (KeyListener window :
          List.of(new Input(), new InputIndependentMainBoard(), new InputIndependentSubboard())) {
        List<String> done = new ArrayList<>();
        ((FloatBoardConfig) Lizzie.config).done = done;
        ((BoardWindowFrame) Lizzie.frame).done = done;
        window.keyPressed(alt(KeyEvent.VK_Q));
        assertEquals("mode 0", done.get(0));
        assertFalse(done.contains("board window closed"));
      }
    } finally {
      Lizzie.config = config;
      Lizzie.frame = frame;
    }
  }

  @Test
  void theSmallBoardsWindowListensToTheKeyThatClosesIt() throws Exception {
    LizzieFrame frame = Lizzie.frame;
    try {
      BoardWindowFrame shown = allocate(BoardWindowFrame.class);
      shown.done = new ArrayList<>();
      Lizzie.frame = shown;
      new InputIndependentSubboard().keyPressed(alt(KeyEvent.VK_A));
      assertEquals(List.of("small board"), shown.done);
    } finally {
      Lizzie.frame = frame;
    }
  }

  private static KeyEvent alt(int key) {
    return new KeyEvent(
        new JLabel(),
        KeyEvent.KEY_PRESSED,
        0,
        InputEvent.ALT_DOWN_MASK,
        key,
        KeyEvent.CHAR_UNDEFINED);
  }

  /** The main window without a board of its own: "Independent main board". */
  private static final class FloatBoardConfig extends Config {
    private List<String> done;

    private FloatBoardConfig() throws IOException {
      super();
    }

    @Override
    public boolean isFloatBoardMode() {
      return true;
    }

    @Override
    public void toggleExtraMode(int mode) {
      done.add("mode " + mode);
    }
  }

  private static final class BoardWindowFrame extends LizzieFrame {
    private List<String> done;

    @Override
    public void toggleIndependentMainBoard() {
      done.add("board window closed");
    }

    @Override
    public void toggleIndependentSubBoard() {
      done.add("small board");
    }

    @Override
    public void refresh() {
      done.add("refresh");
    }
  }

  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
  }
}
