package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

/**
 * A guard who stands on the ground of its painting. It never walks: it leans towards the board when
 * it strikes and starts back when it is hit. How the fight stands shows in one more thing, see
 * {@link Shows}.
 */
final class GuardFigure implements BossFigure {
  /**
   * Where a guard stands.
   *
   * @param across the place of its feet in the painting, as shares of it
   * @param size its height as a share of the scene's
   * @param back how far to the right it is at the end, as a share of the painting
   * @param up how far up it is then
   * @param small and how much smaller it looks from there
   */
  record Place(double across, double foot, double size, double back, double up, double small) {}

  /** What of the picture tells how close the player is to the win. */
  enum Shows {
    /** It steps back into the valley. */
    DISTANCE,
    /** It is ahead, and the player catches up with it. */
    LEAD,
    /** As many tails as offers are left. */
    TAILS,
    /** The mist that will take it rises around it. */
    MIST,
    /** As mist, and the water shows it a second time. */
    MIRROR
  }

  private static final int TAILS = 9;

  /** The painting comes at most so much closer to bring the guard to the middle. */
  private static final double CLOSEST = 1.7;

  private final String scenery;
  private final String id;
  private final Place place;
  private final Shows shows;

  /**
   * @param scenery which painting it stands in: "s-" and this
   * @param id which figure it is: "f-" and this
   */
  GuardFigure(String scenery, String id, Place place, Shows shows) {
    this.scenery = "s-" + scenery;
    this.id = id;
    this.place = place;
    this.shows = shows;
  }

  Shows shows() {
    return shows;
  }

  @Override
  public boolean isLow() {
    return true;
  }

  @Override
  public String scenery() {
    return scenery;
  }

  @Override
  public Rectangle frame(BossArt art, BossView view) {
    Rectangle scene = view.scene();
    int height = view.isSlim() ? scene.height : view.height();
    return around(art, new Rectangle(0, 0, view.width(), height), scene);
  }

  /** The painting where the guard has all of it to itself. */
  Rectangle whole(BossArt art, int width, int height) {
    Rectangle all = new Rectangle(0, 0, width, height);
    return around(art, all, all);
  }

  /** The painting so that it covers {@code all} and the guard stands at the foot of {@code in}. */
  private Rectangle around(BossArt art, Rectangle all, Rectangle in) {
    BufferedImage picture = art.picture(scenery());
    double ratio = picture.getWidth() / (double) picture.getHeight();
    double foot = in.y + in.height * 0.93;
    double least = all.height;
    if (in.width == all.width) least = Math.max(least, all.width / ratio);
    double high = Math.max(foot / place.foot(), in.getCenterX() / place.across() / ratio);
    high = Math.max(least, Math.min(CLOSEST * least, high));
    double wide = high * ratio;
    double x = in.getCenterX() - place.across() * wide;
    double y = foot - place.foot() * high;
    if (in.width == all.width) x = Math.max(all.width - wide, x);
    return new Rectangle(
        (int) Math.round(Math.min(0, x)),
        (int) Math.round(Math.max(all.height - high, Math.min(0, y))),
        (int) Math.ceil(wide),
        (int) Math.ceil(high));
  }

  /** Whether there is a picture of how it turns away. */
  boolean turns(BossArt art) {
    return art.has("f-" + id + "-back");
  }

  @Override
  public void paint(Graphics2D g, BossArt art, BossView view, Mood mood) {
    Rectangle scene = view.scene();
    java.awt.Shape clip = g.getClip();
    g.clip(scene);
    Rectangle frame = frame(art, view);
    paint(g, art, frame, scene.height, "", 1, mood);
    if (shows == Shows.MIST || shows == Shows.MIRROR) {
      mist(g, art, bounds(art, frame, scene.height, mood), mood.progress());
    }
    g.setClip(clip);
  }

  /** The mist it sits in, up to its chest just before the player has won. */
  static void mist(Graphics2D g, BossArt art, Rectangle at, double progress) {
    double up = Math.max(0, Math.min(1, progress));
    if (up <= 0) return;
    double thick = Math.min(1, up * 2.5);
    for (int i = 0; i < 3; i++) {
      double high = at.height * (0.34 + 0.5 * up) * (1 - 0.14 * i);
      double x = at.getCenterX() + at.height * (i - 1) * 0.55;
      double y = at.y + at.height * (1.02 - 0.24 * up);
      TigerFigure.cloud(g, art, x, y, at.height * 2.1, high, 0.8 * thick);
    }
  }

  /** The middle of the guard on the stage, from its feet to its head. */
  Rectangle bounds(BossArt art, Rectangle frame, int scene, Mood mood) {
    double gone = Math.max(0, Math.min(1, mood.progress()));
    double near = Math.max(0, Math.min(1, -mood.progress()));
    if (shows == Shows.LEAD) {
      gone = 1 - gone;
      near = 0;
    }
    double scale = (1 - gone * (1 - place.small())) * (1 + near * 0.1);
    int high = (int) Math.round(scene * place.size() * scale);
    BufferedImage body = art.picture("f-" + id);
    int wide = high * body.getWidth() / Math.max(1, body.getHeight());
    double x = frame.x + (place.across() + gone * place.back()) * frame.width;
    double y = frame.y + (place.foot() - gone * place.up()) * frame.height;
    return new Rectangle((int) Math.round(x - wide / 2.0), (int) Math.round(y - high), wide, high);
  }

  /**
   * @param scene the height of the scene, which its size is measured by
   * @param pose "" for how it stands, or the end of another picture's name
   * @param alpha from 0 to 1, how much of it the mist lets through
   */
  void paint(
      Graphics2D g, BossArt art, Rectangle frame, int scene, String pose, double alpha, Mood mood) {
    if (alpha <= 0 || !art.has("f-" + id + pose)) return;
    Rectangle at = bounds(art, frame, scene, mood);
    double lean = Math.sin(Math.PI * mood.strike()) * 0.07;
    double start = Math.sin(Math.PI * mood.hit()) * 0.04;
    BufferedImage body = art.picture("f-" + id + pose);
    double high = at.height * (1 + lean - start);
    double wide = high * body.getWidth() / body.getHeight();
    double x = at.getCenterX() - wide / 2;
    double y = at.y + at.height - high + at.height * (lean * 0.4 - start * 0.6);
    Composite old = g.getComposite();
    if (alpha < 1) {
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
    }
    if (shows == Shows.MIRROR) reflection(g, art, body, pose, x, y, wide, high, alpha);
    else shadow(g, at.getCenterX(), y + high * 0.985, wide * 0.46);
    if (shows == Shows.TAILS) paintTails(g, art, at.getCenterX(), y, wide, high, mood);
    put(g, art, "f-" + id + pose, x, y, wide, high, scene);
    g.setComposite(old);
  }

  /** The ground is a little darker where it stands. */
  private static void shadow(Graphics2D g, double x, double y, double r) {
    if (r < 2) return;
    Graphics2D flat = (Graphics2D) g.create();
    flat.translate(x, y);
    flat.scale(1, 0.2);
    flat.setPaint(
        new RadialGradientPaint(
            0,
            0,
            (float) r,
            new float[] {0, 0.6f, 1},
            new Color[] {
              new Color(20, 40, 28, 110), new Color(20, 40, 28, 60), new Color(20, 40, 28, 0)
            }));
    flat.fill(new java.awt.geom.Ellipse2D.Double(-r, -r, 2 * r, 2 * r));
    flat.dispose();
  }

  /** Only what the water shows of it, as if it sat there. */
  void reflection(Graphics2D g, BossArt art, Rectangle frame, int scene, double alpha) {
    BufferedImage body = art.picture("f-" + id);
    Rectangle at = bounds(art, frame, scene, new Mood(0, 0, 0, 0));
    reflection(g, art, body, "", at.x, at.y, at.width, at.height, alpha);
  }

  private void reflection(
      Graphics2D g,
      BossArt art,
      BufferedImage body,
      String pose,
      double x,
      double y,
      double wide,
      double high,
      double alpha) {
    Graphics2D water = (Graphics2D) g.create();
    water.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (alpha * 0.42)));
    water.translate(0, 2 * (y + high) - high * 0.03);
    water.scale(1, -1);
    put(water, art, "f-" + id + pose, x, y, wide, high, 0);
    water.dispose();
  }

  /** A fan of tails behind it; the last one fades while the player's move reaches it. */
  private void paintTails(
      Graphics2D g, BossArt art, double x, double y, double wide, double high, Mood mood) {
    if (!art.has("f-foxtail")) return;
    BufferedImage tail = art.picture("f-foxtail");
    double left = TAILS * (1 - Math.max(0, Math.min(1, mood.progress())));
    double long_ = high * 1.02;
    double broad = long_ * tail.getWidth() / tail.getHeight();
    double rootX = x;
    double rootY = y + high * 0.9;
    int shown = (int) Math.ceil(left - 1e-6);
    for (int k = 0; k < shown; k++) {
      // The outer ones first, so that the fan closes towards the middle.
      int i = shown - 1 - k;
      double turn = angle(i);
      double alpha = Math.min(1, left - i);
      Graphics2D one = (Graphics2D) g.create();
      if (alpha < 1) {
        one.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
      }
      one.translate(rootX, rootY);
      one.rotate(turn);
      one.translate(-rootX, -rootY);
      put(one, art, "f-foxtail", rootX - broad / 2, rootY - long_, broad, long_, 0);
      one.dispose();
    }
  }

  /** 0 stands straight up, then they lie alternately to the right and to the left. */
  private static double angle(int i) {
    int step = (i + 1) / 2;
    return Math.toRadians(step * 21) * (i % 2 == 0 ? 1 : -1);
  }

  /** Scaled once to the size it has at rest; the small movements only stretch that. */
  private void put(
      Graphics2D g,
      BossArt art,
      String name,
      double x,
      double y,
      double wide,
      double high,
      int scene) {
    double pixels = Math.max(1, Math.abs(g.getTransform().getScaleX()));
    BufferedImage raw = art.picture(name);
    // Steps of an eighth keep few copies while it grows or shrinks.
    double steps = Math.max(1, Math.ceil(high * pixels / 40)) * 40;
    int h = (int) Math.min(raw.getHeight(), steps);
    int w = Math.max(1, h * raw.getWidth() / raw.getHeight());
    AffineTransform to = AffineTransform.getTranslateInstance(x, y);
    to.scale(wide / w, high / h);
    g.drawImage(art.at(name, w, h), to, null);
  }
}
