package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import java.lang.reflect.Field;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Z hides the engine's moves while it is held and brings back exactly what was shown before. */
class TemporaryBoardTest {
  @TempDir Path tmp;

  private Config oldConfig;
  private Menu oldMenu;
  private BottomToolbar oldToolbar;
  private BoardRenderer oldRenderer;

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    f.setAccessible(true);
    return (T) ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
  }

  static class QuietRenderer extends BoardRenderer {
    QuietRenderer() {
      super(false);
    }

    @Override
    public void clearAfterMove() {}
  }

  @BeforeEach
  void setUp() throws Exception {
    oldConfig = Lizzie.config;
    oldMenu = LizzieFrame.menu;
    oldToolbar = LizzieFrame.toolbar;
    oldRenderer = LizzieFrame.boardRenderer;
    Lizzie.config = ConfigTestHelper.createForTests(tmp);
    LizzieFrame.menu = allocate(Menu.class);
    LizzieFrame.toolbar = allocate(BottomToolbar.class);
    LizzieFrame.boardRenderer = allocate(QuietRenderer.class);
  }

  @AfterEach
  void restore() {
    Lizzie.config = oldConfig;
    LizzieFrame.menu = oldMenu;
    LizzieFrame.toolbar = oldToolbar;
    LizzieFrame.boardRenderer = oldRenderer;
  }

  @Test
  void letsGoOfTheKeyWithTheSameColoursShownAsBefore() throws Exception {
    LizzieFrame frame = allocate(LizzieFrame.class);
    for (boolean black : new boolean[] {true, false}) {
      for (boolean white : new boolean[] {true, false}) {
        Lizzie.config.showBlackCandidates = black;
        Lizzie.config.showWhiteCandidates = white;
        frame.startTemporaryBoard();
        assertEquals(false, Lizzie.config.showBlackCandidates || Lizzie.config.showWhiteCandidates);
        frame.stopTemporaryBoardMaybe();
        assertEquals(black, Lizzie.config.showBlackCandidates);
        assertEquals(white, Lizzie.config.showWhiteCandidates);
      }
    }
  }
}
