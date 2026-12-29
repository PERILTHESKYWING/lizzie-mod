package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Why there is a mountain: the old story of Wang Zhi, who went up to cut wood, watched two
 * immortals play one game of Go, and found the handle of his axe rotted away when it was over. It
 * plays once, before the player sees the mountain for the first time.
 */
final class PrologueFilm implements BossFilm {
  /** Up the mountain, to the two at their game, a hundred years, a free seat, and back. */
  private static final int KNOCK = 2600;

  private static final int GAME = 4800;
  private static final int YEARS = 7000;
  private static final int AXE = 9200;
  private static final int SEAT = 11200;
  private static final int HOME = 13400;
  private static final int END = 14100;

  /** How long mist takes to put one picture in place of the other. */
  private static final int RISE = 1100;

  /** So many days and nights go by while he watches, each quicker than the one before. */
  private static final int DAYS = 5;

  private static final Color DUSK = new Color(0xD9, 0x8E, 0x4A);
  private static final Color NIGHT = new Color(0x1E, 0x3A, 0x3C);
  private static final BossFigure.Mood CALM = new BossFigure.Mood(0, 0, 0, 0);

  private final GuardFigure both;
  private final GuardFigure one;

  /**
   * @param both the two at their game, on the summit
   * @param one the one who still sits there when the player comes, with a free seat before him
   */
  PrologueFilm(GuardFigure both, GuardFigure one) {
    this.both = both;
    this.one = one;
  }

  @Override
  public int millis() {
    return END;
  }

  @Override
  public List<Integer> shots() {
    return List.of(KNOCK, GAME, YEARS, AXE, SEAT, HOME);
  }

  @Override
  public List<Cue> cues() {
    return List.of(
        new Cue(200, "mountain"),
        new Cue(KNOCK, "stone"),
        new Cue(KNOCK + 700, "stone"),
        new Cue(GAME + 500, "stone"),
        new Cue(GAME + 1500, "stone"),
        new Cue(YEARS, "stone"),
        new Cue(YEARS + 700, "stone"),
        new Cue(YEARS + 1200, "stone"),
        new Cue(YEARS + 1600, "stone"),
        new Cue(YEARS + 1900, "stone"));
  }

  @Override
  public boolean isOnStage() {
    return false;
  }

  @Override
  public boolean isOver(double now) {
    return now >= HOME;
  }

  @Override
  public void paint(Graphics2D g, Screen screen, double now) {
    int width = screen.view().width();
    int height = screen.view().height();
    BossArt art = screen.art();
    double leaves = StudyMotion.part(now, HOME, END);
    int band = band(height, screen.view().isSlim());
    int high = height - band;
    // The mountain itself, with its path and everybody on it, comes from below.
    Graphics2D old = (Graphics2D) g.create();
    if (leaves < 1) {
      if (leaves > 0) old.clipRect(0, 0, width, BossMist.line(high, leaves));
      double turns = StudyMotion.part(now, GAME - RISE / 2, GAME + RISE / 2);
      if (turns < 1) up(old, art, width, high, screen.view().isSlim(), now);
      if (turns > 0) {
        Graphics2D next = (Graphics2D) old.create();
        int line = turns < 1 ? Math.max(0, BossMist.line(high, turns)) : 0;
        next.clipRect(0, line, width, high - line);
        summit(next, art, width, high, now);
        next.dispose();
        BossMist.rise(old, art, width, high, turns);
      }
    }
    old.dispose();
    g.clipRect(0, 0, width, height);
    if (leaves > 0) BossMist.rise(g, art, width, high, leaves);
    double sinks = StudyMotion.part(now, HOME + 100, END);
    Rectangle ground = new Rectangle(0, high + (int) Math.round(band * sinks), width, band);
    words(g, ground, screen.view().isSlim(), now);
  }

  /** The right end of the band, or its foot where there is no room beside the words. */
  @Override
  public Rectangle skip(BossView view) {
    int band = band(view.height(), view.isSlim());
    int wide = 110;
    int high = view.isSlim() ? 46 : band;
    return new Rectangle(view.width() - wide, view.height() - high, wide, high);
  }

  private static int band(int height, boolean slim) {
    return slim ? 172 : Math.max(120, height * 17 / 100);
  }

  /** The eye goes up the mountain with him, out of the mist at its foot. */
  private static void up(
      Graphics2D g, BossArt art, int width, int height, boolean slim, double now) {
    String name = slim ? "mountain-tall" : "mountain";
    double climbs = StudyMotion.part(now, 0, GAME + RISE / 2.0);
    double eased = climbs * climbs * (3 - 2 * climbs);
    double closer = 1.35;
    Rectangle all =
        art.covering(name, (int) (width * closer), (int) (height * closer), slim ? 0.5 : 0.3, 0);
    double across = slim ? 0.5 : 0.35;
    int x = all.x - (int) Math.round((width * closer - width) * across);
    int y = -(int) Math.round((all.height - height) * (1 - eased));
    g.clipRect(0, 0, width, height);
    art.draw(g, name, x, y, all.width, all.height);
    BossMist.open(g, art, width, height, StudyMotion.part(now, 0, 1900));
  }

  /**
   * The two at their game; the light of many days passes over them, and only the axe grows old.
   * Then the mist goes by, and one of the seats is free.
   */
  private void summit(Graphics2D g, BossArt art, int width, int height, double now) {
    Rectangle frame = both.whole(art, width, height);
    art.spread(g, both.scenery(), frame, width);
    int scene = height * 7 / 10;
    double frees = StudyMotion.part(now, SEAT - 100, SEAT + 100);
    both.paint(g, art, frame, scene, "", 1 - frees, CALM);
    one.paint(g, art, frame, scene, "", frees, CALM);
    Rectangle at = both.bounds(art, frame, scene, CALM);
    axe(g, art, width, height, at, StudyMotion.part(now, AXE - 900, AXE + 200) * (1 - frees));
    GuardFilms.puff(g, art, width, at, StudyMotion.part(now, SEAT - 700, SEAT + 900));
    double t = (now - YEARS) / (AXE - YEARS);
    if (t <= 0 || t >= 1) return;
    double day = DAYS * Math.pow(t, 1.35) % 1;
    light(g, width, height, DUSK, 0.34 * bump(day, 0.36, 0.22));
    light(g, width, height, NIGHT, 0.5 * bump(day, 0.62, 0.26));
  }

  private static void light(Graphics2D g, int width, int height, Color colour, double alpha) {
    if (alpha <= 0) return;
    g.setColor(StudyUi.alpha(colour, alpha));
    g.fillRect(0, 0, width, height);
  }

  /** 1 at the middle and nothing further away than {@code reach}. */
  private static double bump(double t, double middle, double reach) {
    double away = Math.min(1, Math.abs(t - middle) / reach);
    return 1 - away * away * (3 - 2 * away);
  }

  private static void axe(
      Graphics2D g, BossArt art, int width, int height, Rectangle beside, double alpha) {
    if (alpha <= 0 || !art.has("f-axe")) return;
    BufferedImage picture = art.picture("f-axe");
    int wide = Math.min(width * 9 / 25, height * 9 / 25);
    int high = wide * picture.getHeight() / picture.getWidth();
    int x = Math.max(12, beside.x - wide * 9 / 10);
    Composite old = g.getComposite();
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
    art.draw(g, "f-axe", x, height - high - height / 60, wide, high);
    g.setComposite(old);
  }

  /** The story, one sentence at a time, on solid ground. */
  private static void words(Graphics2D g, Rectangle all, boolean slim, double now) {
    g.setColor(XianjingStyle.LACQUER);
    g.fillRect(all.x, all.y, all.width, all.height + 1);
    Rectangle band = new Rectangle(all.x, all.y, all.width, slim ? all.height - 34 : all.height);
    String skip = StudyTexts.get("Boss.skip");
    g.setFont(StudyUi.font(skip, true, 18));
    g.setColor(XianjingStyle.BRASS);
    FontMetrics metrics = g.getFontMetrics();
    float middle = slim ? all.y + all.height - 23 : (float) all.getCenterY();
    float right = all.x + all.width - 26 - metrics.stringWidth(skip);
    g.drawString(skip, right, StudyUi.baseline(metrics, middle));
    int[] from = {400, KNOCK, GAME, AXE - 400, SEAT};
    for (int i = from.length - 1; i >= 0; i--) {
      if (now < from[i]) continue;
      double in = StudyMotion.part(now, from[i], from[i] + 260);
      double out = i + 1 < from.length ? StudyMotion.part(now, from[i + 1] - 220, from[i + 1]) : 0;
      line(g, StudyTexts.get("Boss.story" + (i + 1)), band, in * (1 - out));
      return;
    }
  }

  private static void line(Graphics2D g, String text, Rectangle band, double in) {
    if (in <= 0) return;
    int size = band.width < 720 ? 23 : 30;
    int width = Math.min(760, band.width - (band.width < 720 ? 48 : 230));
    g.setFont(StudyUi.font(text, false, size));
    int count = StudyUi.wrap(g.getFontMetrics(), text, width).size();
    while (count > 3 && size > 16) {
      g.setFont(StudyUi.font(text, false, --size));
      count = StudyUi.wrap(g.getFontMetrics(), text, width).size();
    }
    // As narrow as it can be in so many lines, or one word is left alone in the last of them.
    while (width > 120 && StudyUi.wrap(g.getFontMetrics(), text, width - 12).size() == count) {
      width -= 12;
    }
    List<String> lines = StudyUi.wrap(g.getFontMetrics(), text, width);
    FontMetrics metrics = g.getFontMetrics();
    int step = size + 9;
    double y = band.getCenterY() - step * (lines.size() - 1) / 2.0;
    g.setColor(StudyUi.mix(XianjingStyle.LACQUER, XianjingStyle.PAPER, in));
    for (String line : lines) {
      g.drawString(
          line,
          (float) (band.getCenterX() - metrics.stringWidth(line) / 2.0),
          StudyUi.baseline(metrics, (float) y));
      y += step;
    }
  }
}
