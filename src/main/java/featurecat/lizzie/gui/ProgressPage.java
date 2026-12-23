package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Progress;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.Scrollable;

/**
 * One page of the progress window. A page paints itself from the {@link Progress} it is given and
 * from how far its movement is; it keeps no other state than what the mouse points at.
 */
abstract class ProgressPage extends JComponent implements Scrollable {
  /** What a page can ask of the window. */
  interface Host {
    ProgressTexts texts();

    /** Shows a game on the main board. */
    void openGame(int gameId);

    /** Loads a game's moves off the event thread and hands them over on it. */
    void moves(int gameId, Consumer<featurecat.lizzie.rating.KifuGame> then);

    /** The sound of a stone. */
    void knock();

    ProgressSeen seen();
  }

  /** A part of the page that answers the mouse. */
  private record Zone(Shape area, Runnable click, String tip) {}

  final Host host;
  final ProgressTexts texts;
  final StudyMotion motion = new StudyMotion();
  Progress data;

  /** How far the page's movement is, 1 when it is over. */
  double moved = 1;

  Point mouse;
  private final List<Zone> zones = new ArrayList<>();
  private List<Zone> painted = List.of();

  ProgressPage(Host host) {
    this.host = host;
    this.texts = host.texts();
    setOpaque(true);
    MouseAdapter mice =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            point(e.getPoint());
          }

          @Override
          public void mouseDragged(MouseEvent e) {
            point(e.getPoint());
          }

          @Override
          public void mouseExited(MouseEvent e) {
            point(null);
          }

          @Override
          public void mousePressed(MouseEvent e) {
            if (e.getButton() == MouseEvent.BUTTON1) click(e.getPoint(), e.getClickCount());
          }
        };
    addMouseListener(mice);
    addMouseMotionListener(mice);
  }

  /** Shows new figures. */
  void show(Progress progress) {
    data = progress;
    revalidate();
    repaint();
  }

  /** The page comes into view: the place for its movement. */
  void enter() {}

  /** The page goes out of view. */
  void leave() {
    motion.stop();
    moved = 1;
  }

  /** Plays the page's movement from 0 to 1. */
  final void play(int millis) {
    motion.play(
        millis,
        t -> {
          moved = t;
          moving(t);
          repaint();
        });
  }

  /** Called at every step of the movement. */
  void moving(double t) {}

  abstract void paint(Graphics2D g, int width, int height);

  /** The height the page wants at a width. */
  abstract int heightFor(int width);

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      g.setColor(ProgressStyle.GROUND);
      g.fillRect(0, 0, getWidth(), getHeight());
      zones.clear();
      if (data != null) paint(g, getWidth(), getHeight());
      painted = List.copyOf(zones);
    } finally {
      g.dispose();
    }
  }

  /** Makes an area answer the mouse. */
  final void zone(Shape area, Runnable click, String tip) {
    zones.add(new Zone(area, click, tip));
  }

  final void zone(double x, double y, double w, double h, Runnable click) {
    zone(new Rectangle((int) x, (int) y, (int) Math.ceil(w), (int) Math.ceil(h)), click, null);
  }

  final boolean over(double x, double y, double w, double h) {
    return mouse != null && mouse.x >= x && mouse.x < x + w && mouse.y >= y && mouse.y < y + h;
  }

  void point(Point p) {
    if (java.util.Objects.equals(p, mouse)) return;
    mouse = p;
    Zone z = at(p);
    setCursor(
        Cursor.getPredefinedCursor(
            z != null && z.click != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    setToolTipText(z == null ? null : z.tip);
    repaint();
  }

  void click(Point p, int count) {
    Zone z = at(p);
    if (z != null && z.click != null) z.click.run();
  }

  private Zone at(Point p) {
    if (p == null) return null;
    for (int i = painted.size() - 1; i >= 0; i--) {
      if (painted.get(i).area.contains(p)) return painted.get(i);
    }
    return null;
  }

  @Override
  public Dimension getPreferredSize() {
    int w = getParent() == null ? 860 : getParent().getWidth();
    return new Dimension(w, data == null ? 0 : heightFor(w));
  }

  @Override
  public Dimension getPreferredScrollableViewportSize() {
    return getPreferredSize();
  }

  @Override
  public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
    return 48;
  }

  @Override
  public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
    return visible.height - 60;
  }

  @Override
  public boolean getScrollableTracksViewportWidth() {
    return true;
  }

  @Override
  public boolean getScrollableTracksViewportHeight() {
    return getParent() != null && getParent().getHeight() > getPreferredSize().height;
  }
}
