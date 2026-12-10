package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.rules.Board;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import javax.swing.JPanel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Ctrl+Z undoes and Ctrl+Y redoes; Always on top moves to Ctrl+Alt+Z; plain Z is unchanged. */
class UndoShortcutTest {
  @TempDir Path tmp;

  /** A frame that records what the Z keys did; created without running its constructor. */
  static class RecordingFrame extends LizzieFrame {
    List<String> calls;

    @Override
    public void toggleAlwaysOntop() {
      calls.add("always on top");
    }

    @Override
    public void startTemporaryBoard() {
      calls.add("temporary board");
      isInTemporaryBoard = true;
    }

    @Override
    public void stopTemporaryBoard() {
      calls.add("stop temporary board");
      isInTemporaryBoard = false;
    }

    @Override
    public void toggleBadMoves() {
      calls.add("bad moves");
    }

    @Override
    public void refresh() {}
  }

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    f.setAccessible(true);
    return (T) ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
  }

  private static KeyEvent key(int id, int code, int modifiers) {
    return new KeyEvent(new JPanel(), id, 1, modifiers, code, KeyEvent.CHAR_UNDEFINED);
  }

  @Test
  void zKeysKeepTheirMeaningsAndCtrlZDoesNotTouchTheTemporaryBoard() throws Exception {
    LizzieFrame previousFrame = Lizzie.frame;
    Config previousConfig = Lizzie.config;
    Board previousBoard = Lizzie.board;
    ResourceBundle previousBundle = Lizzie.resourceBundle;
    RecordingFrame frame = allocate(RecordingFrame.class);
    frame.calls = new ArrayList<>();
    try {
      Lizzie.frame = frame;
      Lizzie.config = ConfigTestHelper.createForTests(tmp);
      Lizzie.board = allocate(Board.class);
      Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings");
      Input input = new Input();
      int ctrl = InputEvent.CTRL_DOWN_MASK;

      // nothing to undo or redo on this board: the keys only report that
      input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_Z, ctrl));
      input.keyReleased(key(KeyEvent.KEY_RELEASED, KeyEvent.VK_Z, ctrl));
      input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_Y, ctrl));
      input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_Z, ctrl | InputEvent.SHIFT_DOWN_MASK));
      assertEquals(List.of(), frame.calls);

      input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_Z, ctrl | InputEvent.ALT_DOWN_MASK));
      input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_Z, 0));
      input.keyReleased(key(KeyEvent.KEY_RELEASED, KeyEvent.VK_Z, 0));
      input.keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_Y, 0));
      assertEquals(
          List.of("always on top", "temporary board", "stop temporary board", "bad moves"),
          frame.calls);
    } finally {
      Lizzie.frame = previousFrame;
      Lizzie.config = previousConfig;
      Lizzie.board = previousBoard;
      Lizzie.resourceBundle = previousBundle;
    }
  }
}
