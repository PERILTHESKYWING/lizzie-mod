package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Progress;
import java.awt.Color;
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

/**
 * One page of Progress on the phone, in place of the desktop's class of that name: the desktop's
 * pages paint themselves with it, and the phone's versions of them ({@code Phone...Page}) lay out
 * the same cards one below the other. A finger has no place to rest without pressing, so only
 * graphs answer to where it is ({@link #graph}).
 */
abstract class ProgressPage extends JComponent {
  /** What a page can ask of the window. */
  interface Host {
    ProgressTexts texts();

    void openGame(int gameId);

    void moves(int gameId, Consumer<featurecat.lizzie.rating.KifuGame> then);

    void knock();

    ProgressSeen seen();

    void train();

    void player(String id);

    void addPlayers();
  }

  private record Zone(Shape area, Runnable click) {}

  /** The room at both sides of a page. */
  static final int PAD = 12;

  static final int GAP = 14;

  final Host host;
  final ProgressTexts texts;
  final StudyMotion motion = new StudyMotion();
  Progress data;

  /** How far the page's movement is, 1 when it is over. */
  double moved = 1;

  /** Where the finger was last on a graph, or null. */
  Point mouse;

  private final List<Zone> zones = new ArrayList<>();
  private final List<Rectangle> graphs = new ArrayList<>();

  /** The height of a page without anything but words. */
  private static final int NOTHING = 160;

  private String said = "";

  /** The height at a width, until something changes. */
  private int measured = -1;

  private int measuredAt;

  ProgressPage(Host host) {
    this.host = host;
    this.texts = host.texts();
    setOpaque(true);
    setBackground(ProgressStyle.GROUND);
    beLong();
    MouseAdapter finger =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            point(e.getPoint());
          }

          @Override
          public void mousePressed(MouseEvent e) {
            click(e.getPoint(), 1);
          }
        };
    addMouseListener(finger);
    addMouseMotionListener(finger);
  }

  void show(Progress progress) {
    data = progress;
    changed();
  }

  /** What there is to say while there is nothing to show. */
  final void said(String words) {
    said = words;
  }

  /** The page may have another height now. */
  final void changed() {
    measured = -1;
    revalidate();
    repaint();
  }

  boolean ready() {
    return data != null;
  }

  void enter() {}

  void leave() {
    motion.stop();
    moved = 1;
    mouse = null;
  }

  final void play(int millis) {
    motion.play(
        millis,
        t -> {
          moved = t;
          moving(t);
          repaint();
        });
  }

  void moving(double t) {}

  abstract void paint(Graphics2D g, int width, int height);

  abstract int heightFor(int width);

  /** Paints a page of the phone from top to bottom; how far down it came is the page's height. */
  double lay(Graphics2D g, int width) {
    return 0;
  }

  /** The height of {@link #lay}, without drawing anything. */
  final int measured(int width) {
    if (measured < 0 || measuredAt != width) {
      measuredAt = width;
      measured = (int) Math.ceil(lay(Graphics2D.blind(0, 0, width, 1), width));
    }
    return measured;
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    zones.clear();
    graphs.clear();
    if (ready()) paint(g, getWidth(), getHeight());
    else ProgressStyle.lines(g, said, false, ProgressStyle.BODY, ProgressStyle.TEXT, PAD + 4, 40, getWidth() - 2.0 * PAD - 8);
    g.dispose();
  }

  final void zone(Shape area, Runnable click, String tip) {
    if (click != null) zones.add(new Zone(area, click));
  }

  final void zone(double x, double y, double w, double h, Runnable click) {
    zone(new Rectangle((int) x, (int) y, (int) Math.ceil(w), (int) Math.ceil(h)), click, null);
  }

  /** A part of the page where the finger points at something: by a tap or by moving sideways. */
  final void graph(double x, double y, double w, double h) {
    graphs.add(new Rectangle((int) x, (int) y, (int) Math.ceil(w), (int) Math.ceil(h)));
  }

  /** Words side by side, one of them chosen, the last one ending at {@code right}. */
  final void tabs(
      Graphics2D g, List<String> names, int chosen, double right, double y, IntConsumer choose) {
    double x = right - tabsWidth(g, names);
    for (int i = 0; i < names.size(); i++) {
      double w = ProgressStyle.width(g, names.get(i), true, ProgressStyle.BODY);
      boolean on = i == chosen;
      Color ink = on ? ProgressStyle.TEXT : ProgressStyle.MUTED;
      ProgressStyle.text(g, names.get(i), true, ProgressStyle.BODY, ink, x, y);
      if (on) {
        g.setColor(ProgressStyle.JADE);
        g.fill(new RoundRectangle2D.Double(x, y + 8, w, 4, 4, 4));
      }
      int index = i;
      zone(x - 10, y - 29, w + 20, 46, () -> choose.accept(index));
      x += w + 24;
    }
  }

  /** The same from the left edge to the right one, each with the same room. */
  final void spread(
      Graphics2D g, List<String> names, int chosen, double x, double y, double w, IntConsumer to) {
    double each = w / names.size();
    for (int i = 0; i < names.size(); i++) {
      String name = names.get(i);
      double tw = ProgressStyle.width(g, name, true, ProgressStyle.BODY);
      double cx = x + (i + 0.5) * each;
      boolean on = i == chosen;
      Color ink = on ? ProgressStyle.TEXT : ProgressStyle.MUTED;
      ProgressStyle.centred(g, name, true, ProgressStyle.BODY, ink, cx, y);
      if (on) {
        g.setColor(ProgressStyle.JADE);
        g.fill(new RoundRectangle2D.Double(cx - tw / 2, y + 8, tw, 4, 4, 4));
      }
      int index = i;
      zone(x + i * each, y - 29, each, 46, () -> to.accept(index));
    }
  }

  static double tabsWidth(Graphics2D g, List<String> names) {
    double w = 24.0 * (names.size() - 1);
    for (String name : names) w += ProgressStyle.width(g, name, true, ProgressStyle.BODY);
    return w;
  }

  final List<String> ranges() {
    List<String> names = new ArrayList<>();
    for (int days : ProgressLevelPage.RANGES) names.add(texts.get("range." + days));
    return names;
  }

  static final int BUTTON = 44;

  static double buttonWidth(Graphics2D g, String words) {
    return ProgressStyle.width(g, words, true, ProgressStyle.BODY) + 34;
  }

  final void button(Graphics2D g, String words, double x, double y, boolean main, Runnable press) {
    button(g, words, x, y, main, ProgressStyle.CARD, press);
  }

  /**
   * @param plain the surface of one that is not the main one
   */
  final void button(
      Graphics2D g,
      String words,
      double x,
      double y,
      boolean main,
      Color plain,
      Runnable press) {
    double w = buttonWidth(g, words);
    g.setColor(main ? new Color(0x17, 0x5F, 0x3A) : ProgressStyle.LIP);
    g.fill(new RoundRectangle2D.Double(x, y + 3, w, BUTTON, 16, 16));
    g.setColor(main ? ProgressStyle.UP : plain);
    g.fill(new RoundRectangle2D.Double(x, y, w, BUTTON, 16, 16));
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

  final void turnButton(
      Graphics2D g, double x, double y, boolean left, boolean can, Runnable press) {
    g.setColor(ProgressStyle.CARD);
    g.fill(new RoundRectangle2D.Double(x, y, 48, 44, 14, 14));
    ProgressArt.chevron(g, x + 24, y + 22, left, can ? ProgressStyle.TEXT : ProgressStyle.LINE);
    if (can) zone(x, y, 48, 44, press);
  }

  /** No finger rests on something without pressing it. */
  final boolean over(double x, double y, double w, double h) {
    return false;
  }

  void point(Point p) {
    if (p == null || p.equals(mouse) || !onGraph(p)) return;
    mouse = p;
    changed();
  }

  void click(Point p, int count) {
    for (int i = zones.size() - 1; i >= 0; i--) {
      if (zones.get(i).area.contains(p)) {
        zones.get(i).click.run();
        return;
      }
    }
    if (onGraph(p)) {
      mouse = p;
      changed();
    } else if (mouse != null) {
      mouse = null;
      changed();
    }
  }

  private boolean onGraph(Point p) {
    for (Rectangle r : graphs) if (r.contains(p)) return true;
    return false;
  }

  @Override
  public Dimension getPreferredSize() {
    int w = getParent() == null ? 370 : getParent().getWidth();
    return new Dimension(w, ready() ? heightFor(w) : NOTHING);
  }
}
