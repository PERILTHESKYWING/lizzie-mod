package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoPosition;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * The phone's stand-in for the practice window: the same board and drills, the board above the
 * column. The title over them is the page's.
 */
final class PracticeWindow {
  private static PracticeWindow current;

  private final PracticeBoard board;
  private final List<Drill> drills;
  private final Side side = new Side();
  private final JPanel place = new JPanel(null);
  private final Aim aim = new Aim();
  private final StudyColumn home = new StudyColumn(StudyUi.PAD - 8);
  private final JComponent list = home.scrolling();
  private Runnable changed = () -> {};
  private Drill drill;
  private boolean shown;

  PracticeWindow(PracticeBoard board, List<Drill> drills) {
    this.board = board;
    this.drills = List.copyOf(drills);
    place.add(board);
    place.add(aim);
    MouseAdapter finger =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent event) {
            aim.at(board.pointAt(event.getPoint()));
          }

          @Override
          public void mouseExited(MouseEvent event) {
            aim.at(-1);
          }
        };
    board.addMouseListener(finger);
    board.addMouseMotionListener(finger);
    board.aimWithFinger();
    board.onClick(
        point -> {
          if (drill != null) drill.clicked(point);
        });
    home();
  }

  /** What to do when another drill, or the list, is on show. */
  void onChange(Runnable changed) {
    this.changed = changed;
  }

  /** The window that was opened, or null. */
  static PracticeWindow current() {
    return current;
  }

  /** The board and the lines a finger aims with. */
  JPanel place() {
    return place;
  }

  JPanel side() {
    return side;
  }

  String title() {
    return drill == null ? StudyTexts.get("Study.practice") : drill.title();
  }

  int drills() {
    return drills.size();
  }

  void open(int index) {
    open(drills.get(index));
  }

  boolean isDrill() {
    return drill != null;
  }

  void show(Object over) {
    shown = true;
    current = this;
    PhoneStudy.desk().page().openPractice();
    if (drill == null) home();
    else drill.opened();
    changed.run();
  }

  void hide() {
    if (!shown) return;
    shown = false;
    if (drill != null) drill.closed();
    board.stop();
  }

  private void open(Drill next) {
    leave();
    drill = next;
    swap(next.view());
    if (shown) next.opened();
    changed.run();
  }

  /** Shows the list of drills. */
  void home() {
    leave();
    drill = null;
    board.show(new GoPosition(19, 19));
    home.clear();
    for (Drill each : drills) {
      home.put(new PracticeRow(each, () -> open(each)), home.getComponentCount() == 0 ? 6 : 4);
    }
    swap(list);
    changed.run();
  }

  private void swap(JComponent view) {
    side.removeAll();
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

  /** As wide as the page gives it, and at least {@code room} high. */
  void fit(int width, int room) {
    side.room = room;
    side.setBounds(0, 0, width, Math.max(room, side.getHeight()));
    side.revalidate();
  }

  /** The board as large as this square. */
  void fitBoard(int size) {
    place.setBounds(0, 0, size, size);
    board.setBounds(0, 0, size, size);
    aim.setBounds(0, 0, size, size);
  }

  /** Two lines through the point under the finger, which hides the point itself. */
  private final class Aim extends JComponent {
    private int point = -1;

    Aim() {
      element().getStyle().setProperty("pointer-events", "none");
    }

    void at(int next) {
      if (next == point) return;
      point = next;
      repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      if (point < 0) return;
      StudyBoard.Grid grid = board.grid();
      Graphics2D g = (Graphics2D) graphics;
      g.setColor(new Color(190, 0, 0, 178));
      g.setStroke(new BasicStroke((float) Math.max(1.2, grid.square() / 14)));
      g.draw(new Line2D.Double(0, grid.y(point), getWidth(), grid.y(point)));
      g.draw(new Line2D.Double(grid.x(point), 0, grid.x(point), getHeight()));
    }
  }

  /** The column, as high as what it holds; the page scrolls. */
  private static final class Side extends JPanel {
    private int room;

    Side() {
      super(new BorderLayout());
      setOpaque(false);
    }

    @Override
    public void doLayout() {
      setBounds(0, 0, getWidth(), Math.max(room, getPreferredSize().height));
      super.doLayout();
    }
  }
}
