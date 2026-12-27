package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The dragon as the river of its valley. What of its body lies there is how much of the group on
 * the board would live: as the group dies the river is a river again, from the tail on.
 */
final class DragonFigure implements BossFigure {
  static final String SCENERY = "dragon";

  /** A painting that is wider and higher than its picture, so that the river can be anywhere. */
  static final int WIDE = 1504;

  static final int HIGH = 756;

  /** What of the painting has to be seen beside the board: the river down to its great bend. */
  private static final Rectangle RIVER = new Rectangle(352, 160, 372, 306);

  /** The middle of the river and its width in the painting, from the far hills on. */
  private static final double[][] BED = {
    {574, 207, 20}, {546, 224, 32}, {500, 246, 46}, {462, 270, 60}, {444, 297, 68},
    {456, 322, 74}, {496, 344, 82}, {543, 367, 92}, {578, 396, 104}, {590, 428, 112}
  };

  /** The river goes on to here below the bend, for a dragon that leaves it. */
  private static final double[][] ON = {{574, 462, 118}, {536, 500, 116}};

  /** How far up the valley the body is lost in the haze, in thicknesses from the far end. */
  private static final double FAR = 1.1;

  private static final double HAZE = 2.6;

  private DragonBody body;
  private Rectangle bodyFor;

  @Override
  public String scenery() {
    return SCENERY;
  }

  /** The painting on the stage: as large as it is in the films, with the river beside the board. */
  @Override
  public Rectangle frame(BossArt art, BossView view) {
    Rectangle scene = view.scene();
    int stage = view.isSlim() ? view.height() - view.band().height : view.height();
    double scale = Math.max(view.width() / (double) WIDE, stage / (double) HIGH);
    double fit =
        Math.min(scene.width / (double) RIVER.width, scene.height / (double) RIVER.height);
    scale = Math.max(scale, fit);
    int wide = (int) Math.ceil(WIDE * scale);
    int high = (int) Math.ceil(HIGH * scale);
    int foot = view.isSlim() ? scene.height : view.height();
    int x = (int) Math.round(scene.getCenterX() - RIVER.getCenterX() * scale);
    int y = (int) Math.round(scene.getCenterY() - RIVER.getCenterY() * scale);
    return new Rectangle(
        Math.max(view.width() - wide, Math.min(0, x)),
        Math.max(foot - high, Math.min(0, y)),
        wide,
        high);
  }

  /** The places of the river on the stage, from its far end to the bend. */
  static List<DragonBody.Node> bed(Rectangle frame, boolean on) {
    double scale = frame.width / (double) WIDE;
    List<DragonBody.Node> bed = new ArrayList<>();
    for (double[][] part : on ? new double[][][] {BED, ON} : new double[][][] {BED}) {
      for (double[] p : part) {
        bed.add(
            new DragonBody.Node(
                frame.x + p[0] * scale, frame.y + p[1] * scale, p[2] * scale * 0.86));
      }
    }
    return bed;
  }

  /** How the body looks in the river, from {@code start} on along its curve. */
  static DragonBody.Skin skin(double place) {
    return place < FAR
        ? DragonBody.Skin.FAR
        : place < HAZE ? DragonBody.Skin.HAZE : DragonBody.Skin.WET;
  }

  private DragonBody body(Rectangle frame) {
    if (body == null || !frame.equals(bodyFor)) {
      body = DragonBody.along(bed(frame, false));
      bodyFor = frame;
    }
    return body;
  }

  @Override
  public void paint(Graphics2D g, BossArt art, BossView view, Mood mood) {
    DragonBody river = body(frame(art, view));
    double gone = Math.max(0, Math.min(1, mood.progress()));
    paint(g, art, river, gone, mood.strike(), mood.hit());
  }

  /**
   * @param gone how much of the body is water again, from the tail
   */
  static void paint(
      Graphics2D g, BossArt art, DragonBody river, double gone, double strike, double hit) {
    if (gone >= 1) return;
    fine(g);
    double all = river.length();
    double tail = gone * (all - 0.9);
    river.paint(g, art, tail, all, 0, DragonFigure::skin);
    // A blow: rings where its body ends now. A move that hurts: the head goes for the board.
    if (hit > 0) rings(g, river.point(tail + 0.3), hit);
    double[] neck = river.point(all);
    double lunge = Math.sin(Math.PI * strike) * neck[3] * 0.16;
    head(g, art, neck[0] + lunge, neck[1] - lunge * 0.4, neck[2], neck[3], 1);
  }

  private static void rings(Graphics2D g, double[] at, double t) {
    for (int i = 0; i < 2; i++) {
      double part = StudyMotion.part(t, i * 0.25, 0.75 + i * 0.25);
      if (part <= 0 || part >= 1) continue;
      double wide = at[3] * (0.6 + 1.6 * StudyMotion.settle(part));
      g.setColor(StudyUi.alpha(new Color(0xFB, 0xFA, 0xF0), 0.8 * (1 - part)));
      g.setStroke(new java.awt.BasicStroke((float) Math.max(1.2, at[3] * 0.045)));
      g.draw(
          new java.awt.geom.Ellipse2D.Double(at[0] - wide / 2, at[1] - wide / 5, wide, wide * 0.4));
    }
  }

  static void fine(Graphics2D g) {
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
  }

  /**
   * Draws the head, seen from above.
   *
   * @param x where the neck ends
   * @param turn the direction it looks in
   * @param thick how thick the neck is
   */
  static void head(
      Graphics2D g,
      BossArt art,
      double x,
      double y,
      double turn,
      double thick,
      double alpha) {
    BufferedImage head = art.picture("dragon-head");
    if (head.getWidth() < 32 || alpha <= 0) return;
    // The neck is a third of the picture's height, at its left edge.
    double scale = thick / (head.getHeight() * 0.33);
    int wide = (int) Math.round(head.getWidth() * scale);
    int high = (int) Math.round(head.getHeight() * scale);
    if (wide < 2 || high < 2) return;
    AffineTransform turned = AffineTransform.getTranslateInstance(x, y);
    turned.rotate(turn);
    turned.scale(scale, scale);
    turned.translate(-head.getWidth() * 0.16, -head.getHeight() / 2.0);
    java.awt.Composite old = g.getComposite();
    if (alpha < 1) {
      g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) alpha));
    }
    g.drawImage(head, turned, null);
    g.setComposite(old);
  }
}
