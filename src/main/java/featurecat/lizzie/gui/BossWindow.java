package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JFrame;

/** The window of the boss fights. The game on the main board is never touched. */
final class BossWindow {
  private final JFrame frame = new JFrame();
  private final BossRoom room;
  private final KeyEventDispatcher keys = this::typed;
  private boolean placed;
  private boolean listening;

  BossWindow(BossRoom room) {
    this.room = room;
    frame.setContentPane(room);
    frame.setTitle(StudyTexts.get("Boss.title"));
    frame.setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
    frame.setMinimumSize(new Dimension(900, 620));
    frame.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent event) {
            listen(false);
            room.rest();
          }
        });
  }

  BossRoom room() {
    return room;
  }

  JFrame frame() {
    return frame;
  }

  /** Opens the window, or brings it to the front; a fight on show stays. */
  void show(Window over) {
    if (!frame.isVisible()) {
      if (over instanceof JFrame main) frame.setIconImages(main.getIconImages());
      if (!placed) place(over);
      placed = true;
      listen(true);
      room.mountain();
      frame.setVisible(true);
    }
    frame.setExtendedState(frame.getExtendedState() & ~JFrame.ICONIFIED);
    frame.toFront();
  }

  private void place(Window over) {
    GraphicsConfiguration screen =
        over == null ? frame.getGraphicsConfiguration() : over.getGraphicsConfiguration();
    Rectangle all = screen.getBounds();
    Insets taken = Toolkit.getDefaultToolkit().getScreenInsets(screen);
    int width = all.width - taken.left - taken.right;
    int height = all.height - taken.top - taken.bottom;
    int tall = Math.min(980, height * 94 / 100);
    frame.setSize(Math.min(width * 96 / 100, tall * 16 / 10), tall);
    frame.setLocation(
        all.x + taken.left + (width - frame.getWidth()) / 2,
        all.y + taken.top + (height - frame.getHeight()) / 2);
  }

  private void listen(boolean on) {
    if (listening == on) return;
    listening = on;
    KeyboardFocusManager focus = KeyboardFocusManager.getCurrentKeyboardFocusManager();
    if (on) focus.addKeyEventDispatcher(keys);
    else focus.removeKeyEventDispatcher(keys);
  }

  private boolean typed(KeyEvent event) {
    if (event.getID() != KeyEvent.KEY_PRESSED || !frame.isFocused()) return false;
    int key = event.getKeyCode();
    if (key == KeyEvent.VK_ESCAPE) return room.escape();
    if (room.screen().isPlaying() && (key == KeyEvent.VK_SPACE || key == KeyEvent.VK_ENTER)) {
      room.screen().next();
      return true;
    }
    return false;
  }
}
