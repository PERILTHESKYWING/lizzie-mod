package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;

/**
 * The tiger on the path that leads out of the mist. How near it is, is how much danger the player's
 * group is in: it comes when the group gets weaker and draws back when it gets safer.
 */
final class TigerFigure implements BossFigure {
  /** The path with room on the right for the board. */
  static final String SCENERY = "tiger";

  static final String FRONT = "f-tiger";
  static final String BACK = "f-tiger-back";

  private static final int WIDE = 1504;
  private static final int HIGH = 576;

  /** The part of the painting in which the tiger comes and goes. */
  private static final Rectangle PATH = new Rectangle(336, 262, 372, 314);

  /** How high the tiger is in the painting at the start of a fight, and when it is beaten. */
  private static final double NEAR = 250;

  private static final double FAR = 90;

  /** The nearest it comes. */
  static final double NEAREST = -0.2;

  /** Where the path goes: how high the tiger is there, and where it sets its paws. */
  private static final double[][] WAY = {
    {18, 545, 380}, {40, 530, 418}, {76, 518, 470}, {130, 512, 492}, {250, 514, 542}, {330, 518, 575}
  };

  /**
   * Where the tiger stands on the stage.
   *
   * @param x the middle of its paws, and {@code y} the ground under them
   * @param high how high it is
   */
  record Place(double x, double y, double high) {}

  @Override
  public boolean isLow() {
    return true;
  }

  @Override
  public String scenery() {
    return SCENERY;
  }

  @Override
  public Rectangle frame(BossArt art, BossView view) {
    Rectangle scene = view.scene();
    int height = view.isSlim() ? scene.height : view.height();
    return BossFrame.of(WIDE, HIGH, PATH, new Rectangle(0, 0, view.width(), height), scene, 1);
  }

  /** The painting when a film shows nothing but the path, from the corner of what is not its band. */
  static Rectangle path(BossView view) {
    Rectangle all = new Rectangle(0, 0, view.width(), view.height() - view.band().height);
    return BossFrame.of(1024, HIGH, new Rectangle(336, 100, 372, 476), all, all, 1);
  }

  /**
   * A place on the path.
   *
   * @param far 0 where it stands when a fight begins, 1 where it gives up, and on into the mist
   */
  static Place place(Rectangle frame, double far) {
    double high = NEAR * Math.pow(FAR / NEAR, Math.max(NEAREST, far));
    int i = 1;
    while (i < WAY.length - 1 && WAY[i][0] < high) i++;
    double t = (high - WAY[i - 1][0]) / (WAY[i][0] - WAY[i - 1][0]);
    double scale = frame.height / (double) HIGH;
    return new Place(
        frame.x + scale * (WAY[i - 1][1] + (WAY[i][1] - WAY[i - 1][1]) * t),
        frame.y + scale * (WAY[i - 1][2] + (WAY[i][2] - WAY[i - 1][2]) * t),
        high * scale);
  }

  @Override
  public void paint(Graphics2D g, BossArt art, BossView view, Mood mood) {
    Rectangle frame = frame(art, view);
    // A move of its own that hurts: it sets one paw forward.
    double step = 0.07 * Math.sin(Math.PI * mood.strike());
    double far = Math.min(1, mood.progress()) - step;
    tiger(g, art, frame, FRONT, far, 1);
    // A blow: mist drifts past it, and behind it the tiger has drawn back.
    if (mood.hit() > 0) puff(g, art, place(frame, far), mood.hit(), 0.85);
  }

  /**
   * Draws the tiger where it stands.
   *
   * @param picture {@link #FRONT} or {@link #BACK}
   * @param seen 1 for all of it, less while the mist takes it
   */
  static void tiger(
      Graphics2D g, BossArt art, Rectangle frame, String picture, double far, double seen) {
    if (seen <= 0 || art.picture(picture).getWidth() < 32) return;
    DragonFigure.fine(g);
    Place at = place(frame, far);
    double haze = Math.max(0, Math.min(0.72, (far - 0.35) * 0.45));
    shadow(g, at, seen * (1 - haze));
    draw(g, art, picture, at, seen);
    draw(g, art, picture + "-mist", at, seen * haze);
    // Low mist lies on the path, thicker further back.
    double low = at.high() * 0.42;
    cloud(
        g, art, at.x(), at.y() + at.high() * 0.03, at.high() * 1.7, low, seen * (0.35 + haze * 0.6));
  }

  private static void draw(Graphics2D g, BossArt art, String name, Place at, double alpha) {
    BufferedImage whole = art.picture(name);
    if (alpha <= 0 || whole.getWidth() < 32) return;
    // Small sizes come from a picture halved before, or fine stripes would flicker.
    int half = 1;
    while (whole.getHeight() / (half * 2) >= at.high()) half *= 2;
    BufferedImage picture =
        half == 1
            ? whole
            : art.at(name, whole.getWidth() / half, whole.getHeight() / half);
    double scale = at.high() / picture.getHeight();
    AffineTransform to =
        AffineTransform.getTranslateInstance(
            at.x() - picture.getWidth() * scale / 2, at.y() - at.high());
    to.scale(scale, scale);
    Composite old = g.getComposite();
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
    g.drawImage(picture, to, null);
    g.setComposite(old);
  }

  private static void shadow(Graphics2D g, Place at, double alpha) {
    for (int i = 4; i > 0; i--) {
      double wide = at.high() * (0.34 + 0.11 * i);
      double deep = wide * 0.2;
      g.setColor(StudyUi.alpha(new Color(38, 44, 26), 0.13 * alpha));
      g.fill(
          new Ellipse2D.Double(
              at.x() - wide / 2, at.y() - at.high() * 0.045 - deep / 2, wide, deep));
    }
  }

  /**
   * Mist that drifts past from the left to the right and hides the tiger for a moment.
   *
   * @param t from 0, not there yet, over 0.5, nothing of the tiger can be seen, to 1
   * @param thick how thick it is at the most
   */
  static void puff(Graphics2D g, BossArt art, Place at, double t, double thick) {
    if (t <= 0 || t >= 1) return;
    double in = Math.min(1, Math.min(t, 1 - t) / 0.3);
    double alpha = thick * in * in * (3 - 2 * in);
    double wide = at.high() * 3.4;
    double x = at.x() + (t - 0.5) * at.high() * 2.2;
    double y = at.y() - at.high() * 0.46;
    cloud(g, art, x, y, wide, at.high() * 1.9, alpha);
    cloud(g, art, x - at.high() * 0.25, y + at.high() * 0.08, wide * 0.86, at.high() * 1.7, alpha);
  }

  private static void cloud(
      Graphics2D g, BossArt art, double x, double y, double wide, double high, double alpha) {
    BufferedImage puff = art.picture("cloud");
    if (alpha <= 0 || puff.getWidth() < 32) return;
    Composite old = g.getComposite();
    g.setComposite(
        AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, alpha)));
    AffineTransform to = AffineTransform.getTranslateInstance(x - wide / 2, y - high / 2);
    to.scale(wide / puff.getWidth(), high / puff.getHeight());
    g.drawImage(puff, to, null);
    g.setComposite(old);
  }
}
