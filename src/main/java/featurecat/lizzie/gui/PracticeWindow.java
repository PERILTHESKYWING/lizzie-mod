package featurecat.lizzie.gui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JPanel;

/**
 * The practice window: a board of its own, and beside it the list of drills or the drill on show.
 * The game on the main board is never touched.
 */
final class PracticeWindow {
  private static final int COLUMN = 360;

  private final JFrame frame = new JFrame();
  private final PracticeBoard board;
  private final List<Drill> drills;
  private final JPanel side = new JPanel(new BorderLayout());
  private final PracticeHead head;
  private final StudyColumn home = new StudyColumn(StudyUi.PAD - 8);
  private final javax.swing.JComponent list = home.scrolling();
  private final KeyEventDispatcher keys = this::typed;
  private Drill drill;
  private boolean listening;
  private boolean placed;

  PracticeWindow(PracticeBoard board, List<Drill> drills) {
    this.board = board;
    this.drills = List.copyOf(drills);
    this.head = new PracticeHead(this::home);
    board.onClick(
        point -> {
          if (drill != null) drill.clicked(point);
        });
    side.setBackground(StudyUi.SURFACE);
    side.setPreferredSize(new Dimension(COLUMN, 0));
    JPanel top = new JPanel(new BorderLayout());
    top.setOpaque(false);
    top.setBorder(BorderFactory.createEmptyBorder(16, StudyUi.PAD - 8, 12, StudyUi.PAD));
    top.add(head);
    side.add(top, BorderLayout.NORTH);
    JPanel all = new JPanel(new BorderLayout());
    all.setBackground(StudyUi.SURFACE);
    all.add(board, BorderLayout.CENTER);
    all.add(side, BorderLayout.EAST);
    frame.setContentPane(all);
    frame.setTitle(StudyTexts.get("Study.practice"));
    frame.setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
    frame.setMinimumSize(new Dimension(820, 560));
    frame.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent event) {
            hidden();
          }
        });
    home();
  }

  JFrame frame() {
    return frame;
  }

  Drill drill() {
    return drill;
  }

  /** Opens the window, or brings it to the front; the drill on show stays. */
  void show(Window over) {
    if (!frame.isVisible()) {
      if (over instanceof JFrame main) frame.setIconImages(main.getIconImages());
      if (!placed) place(over); // its size is no sign: a minimum size sets it
      listen(true);
      frame.setVisible(true);
      if (drill == null) home();
      else drill.opened();
    }
    frame.setExtendedState(frame.getExtendedState() & ~JFrame.ICONIFIED);
    frame.toFront();
  }

  void open(int number) {
    open(drills.get(number));
  }

  /** Shows a drill. */
  void open(Drill next) {
    if (drill == next) return;
    leave();
    drill = next;
    head.show(next.title(), true);
    swap(next.view());
    if (frame.isVisible()) next.opened();
  }

  /** Shows the list of drills. */
  void home() {
    leave();
    drill = null;
    board.show(new featurecat.lizzie.explorer.GoPosition(19, 19));
    head.show(StudyTexts.get("Study.practice"), false);
    home.clear();
    for (Drill each : drills) {
      home.put(new PracticeRow(each, () -> open(each)), home.getComponentCount() == 0 ? 6 : 4);
    }
    swap(list);
  }

  private void swap(javax.swing.JComponent view) {
    if (side.getComponentCount() > 1) side.remove(1);
    side.add(view, BorderLayout.CENTER);
    StudyPanel.refresh(side);
  }

  private void leave() {
    if (drill == null) return;
    drill.closed();
    board.stop();
    board.overlay().clear();
    board.ghost(null);
  }

  private void hidden() {
    listen(false);
    if (drill != null) drill.closed();
    board.stop();
  }

  private void place(Window over) {
    placed = true;
    GraphicsConfiguration screen =
        over == null ? frame.getGraphicsConfiguration() : over.getGraphicsConfiguration();
    Rectangle room = screen.getBounds();
    java.awt.Insets taken = Toolkit.getDefaultToolkit().getScreenInsets(screen);
    int width = room.width - taken.left - taken.right;
    int height = room.height - taken.top - taken.bottom;
    int tall = Math.min(920, height * 9 / 10);
    frame.setSize(Math.min(width * 95 / 100, tall - 30 + COLUMN), tall);
    frame.setLocation(
        room.x + taken.left + (width - frame.getWidth()) / 2,
        room.y + taken.top + (height - frame.getHeight()) / 2);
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
    if (drill != null && drill.typed(event)) return true;
    if (event.getKeyCode() == KeyEvent.VK_ESCAPE && drill != null) {
      home();
      return true;
    }
    return false;
  }
}
