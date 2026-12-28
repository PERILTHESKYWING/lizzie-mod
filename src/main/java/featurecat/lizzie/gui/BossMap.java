package featurecat.lizzie.gui;

import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Climb;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.JComponent;

/** The mountain: everybody who waits on it, from the foot of the path up to the summit. */
final class BossMap extends JComponent {
  /**
   * Where somebody stands, as shares of the painting.
   *
   * @param left whether the name is on the left of the picture
   */
  private record Place(double x, double y, boolean left) {}

  /** The middle of the path in the paintings: how far down, and how far across the wide one. */
  private static final double MIDDLE = 0.52;

  private static final double ACROSS = 0.4;

  private static final Map<Boss, Place> WIDE = new EnumMap<>(Boss.class);
  private static final Map<Boss, Place> TALL = new EnumMap<>(Boss.class);

  static {
    WIDE.put(Boss.FOX, new Place(0.300, 0.925, false));
    WIDE.put(Boss.TIGER, new Place(0.368, 0.815, true));
    WIDE.put(Boss.MONKEY, new Place(0.388, 0.708, false));
    WIDE.put(Boss.TORTOISE, new Place(0.455, 0.622, false));
    WIDE.put(Boss.DRAGON, new Place(0.432, 0.528, true));
    WIDE.put(Boss.RIVAL, new Place(0.487, 0.436, false));
    WIDE.put(Boss.MIRROR, new Place(0.503, 0.338, true));
    WIDE.put(Boss.IMMORTAL, new Place(0.493, 0.222, false));
    TALL.put(Boss.FOX, new Place(0.560, 0.795, false));
    TALL.put(Boss.TIGER, new Place(0.392, 0.715, true));
    TALL.put(Boss.MONKEY, new Place(0.722, 0.607, true));
    TALL.put(Boss.TORTOISE, new Place(0.452, 0.545, true));
    TALL.put(Boss.DRAGON, new Place(0.630, 0.492, false));
    TALL.put(Boss.RIVAL, new Place(0.412, 0.446, true));
    TALL.put(Boss.MIRROR, new Place(0.500, 0.362, false));
    TALL.put(Boss.IMMORTAL, new Place(0.566, 0.250, false));
  }

  private final BossArt art;
  private final Consumer<Boss> choose;
  private final BossKeys keys = new BossKeys(this);
  private Climb climb;
  private Boss chosen = Boss.DRAGON;
  private boolean slim;
  private int free;

  /** How far down the painting the middle of the room is, on its way to the chosen one. */
  private double looksAt = 0.5;

  private final StudyMotion way = new StudyMotion();

  BossMap(BossArt art, Consumer<Boss> choose) {
    this.art = art;
    this.choose = choose;
  }

  void show(Climb climb, Boss chosen) {
    boolean moves = this.climb != null && isShowing();
    this.climb = climb;
    this.chosen = chosen;
    double from = looksAt;
    double to = places().get(chosen).y();
    if (!moves || from == to) {
      looksAt = to;
      repaint();
      return;
    }
    way.play(
        420,
        t -> {
          looksAt = from + (to - from) * StudyMotion.settle(t);
          repaint();
        });
  }

  /**
   * @param free how much of the width nothing covers: the path stays inside it
   */
  void free(int free) {
    this.free = free;
  }

  /** On a phone the painting is a tall one. */
  void slim(boolean slim) {
    this.slim = slim;
  }

  private Map<Boss, Place> places() {
    return slim ? TALL : WIDE;
  }

  /**
   * Where the painting lies: it covers everything there is. Where the path is higher than the room,
   * as on a small phone, it stands so that the chosen one is in the middle.
   */
  private Rectangle painting() {
    BufferedImage picture = art.picture(name());
    double scale =
        Math.max(
            getWidth() / (double) picture.getWidth(), getHeight() / (double) picture.getHeight());
    int wide = (int) Math.ceil(picture.getWidth() * scale);
    int high = (int) Math.ceil(picture.getHeight() * scale);
    double middle = fits(high) ? MIDDLE : looksAt;
    int y = (int) Math.round(getHeight() / 2.0 - middle * high);
    int x = slim ? (getWidth() - wide) / 2 : (int) Math.round(free / 2.0 - ACROSS * wide);
    return new Rectangle(
        Math.max(getWidth() - wide, Math.min(0, x)),
        Math.max(getHeight() - high, Math.min(0, y)),
        wide,
        high);
  }

  /** Whether everybody can be seen at once. */
  private boolean fits(int high) {
    double from = places().get(Boss.IMMORTAL).y();
    double to = places().get(Boss.FOX).y();
    return (to - from) * high + face() + 16 <= getHeight();
  }

  private String name() {
    return slim ? "mountain-tall" : "mountain";
  }

  /** The middle of somebody's picture, in the map's pixels. */
  java.awt.Point spot(Boss boss) {
    Rectangle painting = painting();
    Place place = places().get(boss);
    return new java.awt.Point(
        (int) Math.round(painting.x + place.x() * painting.width),
        (int) Math.round(painting.y + place.y() * painting.height));
  }

  private int face() {
    return slim ? 52 : Math.max(60, Math.min(84, getHeight() / 11));
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    keys.begin();
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      Rectangle all = painting();
      art.draw(g, name(), all.x, all.y, all.width, all.height);
      if (climb == null) return;
      for (Boss boss : Boss.values()) paintStop(g, boss);
    } finally {
      g.dispose();
    }
  }

  private void paintStop(Graphics2D g, Boss boss) {
    java.awt.Point at = spot(boss);
    boolean open = climb.isOpen(boss);
    boolean on = boss == chosen;
    int size = face();
    double x = at.x - size / 2.0;
    double y = at.y - size / 2.0;
    String words = BossWords.name(boss);
    int text = slim ? 17 : 19;
    g.setFont(StudyUi.font(words, true, text));
    FontMetrics metrics = g.getFontMetrics();
    int plate = metrics.stringWidth(words) + 26;
    int high = text + 15;
    int marks = climb.record(boss).marks();
    boolean left = places().get(boss).left();
    double px = left ? x - plate + 8 : x + size - 8;
    double py = at.y - high / 2.0;
    boolean over =
        keys.area(
            new Rectangle((int) Math.min(x, px), (int) y, (int) (size + plate - 8), size),
            () -> choose.accept(boss));
    g.setColor(on ? XianjingStyle.LACQUER : StudyUi.alpha(XianjingStyle.LACQUER, 0.9));
    g.fill(new RoundRectangle2D.Double(px, py, plate, high, high, high));
    g.setColor(
        !open ? XianjingStyle.DISABLED : on || over ? XianjingStyle.BRASS : XianjingStyle.PAPER);
    g.drawString(
        words,
        (float) (left ? px + 10 : px + 16),
        StudyUi.baseline(metrics, (float) (py + high / 2.0)));
    paintFace(g, boss, x, y, size, open);
    g.setStroke(new BasicStroke(on ? 4 : 2.5f));
    g.setColor(on ? XianjingStyle.BRASS : over ? Color.WHITE : XianjingStyle.PAPER);
    g.draw(new Ellipse2D.Double(x, y, size, size));
    for (int i = 0; i < marks; i++) {
      double r = slim ? 7 : 8;
      double cx = at.x + (i - (marks - 1) / 2.0) * r * 2.3;
      paintStone(g, cx, y + size - 1, r);
    }
  }

  private void paintFace(Graphics2D g, Boss boss, double x, double y, int size, boolean open) {
    java.awt.Shape clip = g.getClip();
    g.clip(new Ellipse2D.Double(x, y, size, size));
    art.cover(g, "face-" + boss.id(), (int) x, (int) y, size + 1, size + 1, 0.5, 0.5);
    if (!open) {
      g.setColor(StudyUi.alpha(BossArt.MIST, 0.78));
      g.fill(new Ellipse2D.Double(x, y, size, size));
    }
    g.setClip(clip);
  }

  /**
   * A white stone for a win, another for one without a step back, another for one without a slip.
   */
  private static void paintStone(Graphics2D g, double x, double y, double r) {
    g.setColor(new Color(30, 44, 36, 90));
    g.fill(new Ellipse2D.Double(x - r + 0.5, y - r + 1.5, 2 * r, 2 * r));
    g.setColor(new Color(0xFB, 0xFA, 0xF4));
    g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    g.setStroke(new BasicStroke(1));
    g.setColor(new Color(0x9A, 0x9C, 0x90));
    g.draw(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
  }
}
