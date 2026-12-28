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
  /** Up the mountain, to the two at their game, a hundred years, and back to the mountain. */
  private static final int KNOCK = 3000;

  private static final int GAME = 5600;
  private static final int YEARS = 8300;
  private static final int AXE = 10900;
  private static final int HOME = 13400;
  private static final int END = 16000;

  /** How long mist takes to put one picture in place of the other. */
  private static final int RISE = 1100;

  /** So many days and nights go by while he watches, each quicker than the one before. */
  private static final int DAYS = 5;

  private static final Color DUSK = new Color(0xD9, 0x8E, 0x4A);
  private static final Color NIGHT = new Color(0x1E, 0x3A, 0x3C);
  private static final BossFigure.Mood CALM = new BossFigure.Mood(0, 0, 0, 0);

  private final GuardFigure immortals;

  /**
   * @param immortals the two at their game, as they stand on the summit
   */
  PrologueFilm(GuardFigure immortals) {
    this.immortals = immortals;
  }

  @Override
  public int millis() {
    return END;
  }

  @Override
  public List<Integer> shots() {
    return List.of(KNOCK, GAME, YEARS, AXE, HOME);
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
        new Cue(YEARS + 800, "stone"),
        new Cue(YEARS + 1400, "stone"),
        new Cue(YEARS + 1850, "stone"),
        new Cue(YEARS + 2200, "stone"));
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
    double leaves = StudyMotion.part(now, HOME, HOME + RISE);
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
    double sinks = StudyMotion.part(now, END - 500, END);
    words(g, new Rectangle(0, high + (int) Math.round(band * sinks), width, band), now);
  }

  private static int band(int height, boolean slim) {
    return slim ? 150 : Math.max(120, height * 17 / 100);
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

  /** The two at their game; the light of many days passes over them, and only the axe grows old. */
  private void summit(Graphics2D g, BossArt art, int width, int height, double now) {
    Rectangle frame = immortals.whole(art, width, height);
    art.spread(g, immortals.scenery(), frame, width);
    int scene = height * 7 / 10;
    immortals.paint(g, art, frame, scene, "", 1, CALM);
    Rectangle at = immortals.bounds(art, frame, scene, CALM);
    axe(g, art, width, height, at, StudyMotion.part(now, AXE - 900, AXE + 200));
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
    int wide = Math.min(width * 2 / 5, height * 2 / 5);
    int high = wide * picture.getHeight() / picture.getWidth();
    int x = Math.min(width - wide - 12, beside.x + beside.width);
    Composite old = g.getComposite();
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
    art.draw(g, "f-axe", x, height - high - height / 30, wide, high);
    g.setComposite(old);
  }

  /** The story, one sentence at a time, on solid ground. */
  private static void words(Graphics2D g, Rectangle band, double now) {
    g.setColor(XianjingStyle.LACQUER);
    g.fillRect(band.x, band.y, band.width, band.height + 1);
    int[] from = {500, KNOCK, GAME, AXE - 400, HOME};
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
    int width = Math.min(760, band.width - 48);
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
