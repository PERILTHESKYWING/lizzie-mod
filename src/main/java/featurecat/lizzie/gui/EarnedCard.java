package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Ledger;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.HierarchyBoundsAdapter;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;

/**
 * A card at the foot of the window for what training has just earned: the pale badge turns over
 * like a coin and is in colour, then its new star lands. It leaves by itself; a click opens the
 * page the badge is on.
 */
final class EarnedCard extends JComponent {
  static final int WIDTH = 372;
  static final int HEIGHT = 116;
  private static final int EDGE = 20;
  private static final int BADGE = 84;

  /** The whole visit, and what happens when in it. */
  private static final int MILLIS = 5200;

  private static final double RISEN = 280.0 / MILLIS;
  private static final double TURNED = 900.0 / MILLIS;
  private static final double LANDED = 1200.0 / MILLIS;
  private static final double LEAVES = (MILLIS - 240.0) / MILLIS;

  /** More than so many at once would be a parade. */
  private static final int MOST = 3;

  private final ProgressTexts texts;
  private final Supplier<JLayeredPane> window;
  private final StudyMotion motion;
  private final Deque<Ledger.News> waiting = new ArrayDeque<>();
  private Ledger.News news;
  private double moved;
  private boolean held;

  /**
   * @param window where the player is looking
   * @param open shows the page of an achievement or a title
   */
  EarnedCard(
      ProgressTexts texts,
      Supplier<JLayeredPane> window,
      StudyMotion motion,
      Consumer<ProgressNav.Place> open) {
    this.texts = texts;
    this.window = window;
    this.motion = motion;
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    setSize(WIDTH, HEIGHT);
    setVisible(false);
    addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent e) {
            ProgressNav.Place place =
                news.feat() == null ? ProgressNav.Place.TITLES : ProgressNav.Place.FEATS;
            waiting.clear();
            leave();
            open.accept(place);
          }

          @Override
          public void mouseEntered(MouseEvent e) {
            held = true;
          }

          @Override
          public void mouseExited(MouseEvent e) {
            held = false;
            if (!motion.isRunning() && isVisible()) away();
          }
        });
    addHierarchyBoundsListener(
        new HierarchyBoundsAdapter() {
          @Override
          public void ancestorResized(HierarchyEvent e) {
            if (isVisible()) place();
          }
        });
  }

  /** Shows these one after another, the greatest last. */
  void show(List<Ledger.News> all) {
    List<Ledger.News> best =
        all.stream()
            .sorted(
                Comparator.comparing((Ledger.News n) -> n.feat() == null)
                    .thenComparing(Ledger.News::bonus))
            .toList();
    waiting.addAll(best.subList(Math.max(0, best.size() - MOST), best.size()));
    // the window may have closed under a card the mouse held
    if (news == null || !motion.isRunning() && !isShowing()) next();
  }

  /** What is on the card, or null. */
  Ledger.News news() {
    return news;
  }

  private void next() {
    if (!isShowing()) held = false;
    news = waiting.poll();
    if (news == null) {
      leave();
      return;
    }
    JLayeredPane pane = window.get();
    if (pane == null) {
      waiting.clear();
      news = null;
      return;
    }
    if (getParent() != pane) {
      if (getParent() != null) getParent().remove(this);
      pane.add(this, JLayeredPane.POPUP_LAYER);
    }
    moved = 0;
    place();
    setVisible(true);
    motion.play(MILLIS, this::move, this::ended);
  }

  private void move(double t) {
    boolean still = moved > LANDED && t < LEAVES;
    moved = t;
    place();
    if (!still) repaint();
    if (held && t >= LEAVES - 0.02 && t < LEAVES) motion.stop(); // stays while it is looked at
  }

  /** It was only held by the mouse. */
  private void away() {
    double from = Math.max(moved, LEAVES);
    motion.play(240, t -> move(from + (1 - from) * t), this::ended);
  }

  private void ended() {
    news = null;
    next();
  }

  private void leave() {
    motion.stop();
    news = null;
    held = false;
    setVisible(false);
    if (getParent() != null) {
      java.awt.Container was = getParent();
      was.remove(this);
      was.repaint(getX(), getY(), getWidth(), getHeight());
    }
  }

  private void place() {
    if (getParent() == null) return;
    double up =
        StudyMotion.settle(StudyMotion.part(moved, 0, RISEN))
            - Math.pow(StudyMotion.part(moved, LEAVES, 1), 2);
    setLocation(
        getParent().getWidth() - WIDTH - EDGE,
        getParent().getHeight() - (int) Math.round((HEIGHT + EDGE) * up));
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(WIDTH, HEIGHT);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (news == null) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      ProgressStyle.card(g, 2, 2, WIDTH - 4, HEIGHT - 8, ProgressStyle.CARD);
      badge(g, 18, (HEIGHT - 6 - BADGE) / 2.0);
      double x = 18 + BADGE + 18;
      double room = WIDTH - x - 20;
      boolean title = news.feat() == null;
      String name =
          title ? texts.of(news.title().key()) : ProgressFeatsPage.name(texts, news.feat());
      ProgressStyle.fitted(g, name, true, ProgressStyle.HEAD, ProgressStyle.TEXT, x, 48, room);
      String sum =
          title
              ? texts.format("points.sum", texts.count(news.title().points))
              : texts.format("bonus", texts.count(news.bonus()));
      if (!title) {
        stars(g, x + 10, 74);
        x += 86;
        room -= 86;
      }
      ProgressStyle.fitted(g, sum, true, ProgressStyle.BODY, ProgressStyle.HONEY, x, 81, room);
    } finally {
      g.dispose();
    }
  }

  /** Turns over once: the side it comes with is pale, the other one in colour. */
  private void badge(Graphics2D g, double x, double y) {
    double t = StudyMotion.part(moved, RISEN, TURNED);
    double turn = Math.cos(Math.PI * StudyMotion.settle(t));
    boolean first = news.feat() == null || news.step() == 0;
    boolean coloured = turn < 0 || !first;
    double wide = Math.max(0.02, Math.abs(turn));
    AffineTransform before = g.getTransform();
    g.translate(x + BADGE / 2.0, y + BADGE / 2.0);
    g.scale(wide, 1);
    if (news.feat() == null) {
      ProgressPins.crest(g, news.title(), coloured, -BADGE / 2.0, -BADGE / 2.0, BADGE);
    } else {
      ProgressPins.badge(g, news.feat(), coloured, -BADGE / 2.0, -BADGE / 2.0, BADGE);
    }
    g.setTransform(before);
  }

  private void stars(Graphics2D g, double x, double y) {
    double t = StudyMotion.part(moved, TURNED, LANDED);
    double r = 9;
    ProgressArt.stars(g, t < 1 ? news.step() - 1 : news.step(), x + 2.3 * r, y, r);
    if (news.step() == 0 || t <= 0 || t >= 1) return;
    g.setColor(ProgressStyle.GOLD);
    g.fill(
        ProgressArt.star(x + (news.step() - 1) * 2.3 * r, y, r + 14 * (1 - StudyMotion.settle(t))));
  }
}
