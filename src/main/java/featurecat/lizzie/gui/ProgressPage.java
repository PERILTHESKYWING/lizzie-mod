package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Progress;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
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

    /** Opens the window with the drills. */
    void train();

    /** Shows everything known about a player. */
    void player(String id);

    /** Asks for players to hang on the wall. */
    void addPlayers();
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

  /** Whether there is something to show. */
  boolean ready() {
    return data != null;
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
      if (ready()) paint(g, getWidth(), getHeight());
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

  /**
   * Words side by side, one of them chosen.
   *
   * @param right where the last one ends
   * @param y the line they are written on
   */
  final void tabs(
      Graphics2D g, List<String> names, int chosen, double right, double y, IntConsumer choose) {
    double x = right;
    for (int i = names.size() - 1; i >= 0; i--) {
      double w = ProgressStyle.width(g, names.get(i), true, ProgressStyle.BODY);
      x -= w;
      boolean on = i == chosen;
      ProgressStyle.text(
          g,
          names.get(i),
          true,
          ProgressStyle.BODY,
          on || over(x - 10, y - 26, w + 20, 40) ? ProgressStyle.TEXT : ProgressStyle.MUTED,
          x,
          y);
      if (on) {
        g.setColor(ProgressStyle.JADE);
        g.fill(new RoundRectangle2D.Double(x, y + 8, w, 4, 4, 4));
      }
      int index = i;
      zone(x - 10, y - 26, w + 20, 40, () -> choose.accept(index));
      x -= 26;
    }
  }

  /** How wide {@link #tabs} are together. */
  static double tabsWidth(Graphics2D g, List<String> names) {
    double w = 26.0 * (names.size() - 1);
    for (String name : names) w += ProgressStyle.width(g, name, true, ProgressStyle.BODY);
    return w;
  }

  /** The names of the stretches of time a page can look at. */
  final List<String> ranges() {
    List<String> names = new ArrayList<>();
    for (int days : ProgressLevelPage.RANGES) names.add(texts.get("range." + days));
    return names;
  }

  static final int BUTTON = 42;

  static double buttonWidth(Graphics2D g, String words) {
    return ProgressStyle.width(g, words, true, ProgressStyle.BODY) + 40;
  }

  /** A button with words on it. */
  final void button(Graphics2D g, String words, double x, double y, boolean main, Runnable press) {
    button(g, words, x, y, main, ProgressStyle.CARD, press);
  }

  /**
   * A button with words on it.
   *
   * @param plain the surface of one that is not the main one: it has to stand out from what it is
   *     on
   */
  final void button(
      Graphics2D g, String words, double x, double y, boolean main, Color plain, Runnable press) {
    double w = buttonWidth(g, words);
    boolean over = over(x, y, w, BUTTON);
    Shape face = new RoundRectangle2D.Double(x, y, w, BUTTON, 16, 16);
    g.setColor(main ? new Color(0x17, 0x5F, 0x3A) : ProgressStyle.LIP);
    g.fill(new RoundRectangle2D.Double(x, y + 3, w, BUTTON, 16, 16));
    if (main) g.setColor(over ? ProgressStyle.JADE : ProgressStyle.UP);
    else g.setColor(over ? ProgressStyle.RAISED : plain);
    g.fill(face);
    ProgressStyle.centred(
        g,
        words,
        true,
        ProgressStyle.BODY,
        main ? Color.WHITE : ProgressStyle.TEXT,
        x + w / 2,
        y + BUTTON / 2.0 + 6.5);
    zone(x, y, w, BUTTON, press);
  }

  /** A small button with an arrow to the left or right. */
  final void turnButton(
      Graphics2D g, double x, double y, boolean left, boolean can, Runnable press) {
    g.setColor(can && over(x, y, 42, 36) ? ProgressStyle.RAISED : ProgressStyle.CARD);
    g.fill(new RoundRectangle2D.Double(x, y, 42, 36, 14, 14));
    ProgressArt.chevron(g, x + 21, y + 18, left, can ? ProgressStyle.TEXT : ProgressStyle.LINE);
    if (can) zone(x, y, 42, 36, press);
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
    return new Dimension(w, ready() ? heightFor(w) : 0);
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
