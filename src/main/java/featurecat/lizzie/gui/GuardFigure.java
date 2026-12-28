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
 * it strikes, starts back when it is hit, and steps back into the valley as the player gets closer
 * to the win.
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

  private static final int TAILS = 9;

  /** The painting comes at most so much closer to bring the guard to the middle. */
  private static final double CLOSEST = 1.7;

  private final String id;
  private final Place place;
  private final boolean tails;
  private final boolean mirrored;

  /**
   * @param tails whether it is the Fox: as many tails as offers are left
   * @param mirrored whether it sits at the water that shows it a second time
   */
  GuardFigure(String id, Place place, boolean tails, boolean mirrored) {
    this.id = id;
    this.place = place;
    this.tails = tails;
    this.mirrored = mirrored;
  }

  @Override
  public boolean isLow() {
    return true;
  }

  @Override
  public String scenery() {
    return "s-" + id;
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
    paint(g, art, frame(art, view), scene.height, "", 1, mood);
    g.setClip(clip);
  }

  /** The middle of the guard on the stage, from its feet to its head. */
  Rectangle bounds(BossArt art, Rectangle frame, int scene, Mood mood) {
    double gone = Math.max(0, Math.min(1, mood.progress()));
    double near = Math.max(0, Math.min(1, -mood.progress()));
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
    if (mirrored) reflection(g, art, body, pose, x, y, wide, high, alpha);
    else shadow(g, at.getCenterX(), y + high * 0.985, wide * 0.46);
    if (tails) paintTails(g, art, at.getCenterX(), y, wide, high, mood);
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
