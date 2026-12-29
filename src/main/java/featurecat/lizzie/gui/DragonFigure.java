package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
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

  /** The painting as it was before there was room for a board in it: its upper left part. */
  static final String VALLEY = "s-dragon";

  private static final int VALLEY_WIDE = 1024;
  private static final int VALLEY_HIGH = 576;

  /** Where the middle of a slim stage is in it, so that the head comes up inside. */
  private static final double HEAD = 0.625;

  /** What of the painting has to be seen beside the board: the river down to its great bend. */
  private static final Rectangle RIVER = new Rectangle(352, 160, 372, 306);

  /** The middle of the river and its width in the painting, from the far hills on. */
  private static final double[][] BED = {
    {574, 207, 20}, {546, 224, 32}, {500, 246, 46}, {462, 270, 60}, {444, 297, 68},
    {456, 322, 74}, {496, 344, 82}, {542, 366, 92}, {580, 390, 102}, {612, 416, 106}
  };

  /** How far up the valley the body is lost in the haze, in thicknesses from the far end. */
  private static final double FAR = 1.1;

  private static final double HAZE = 2.6;

  /** How thick the neck is in the picture of the head, as a share of its height. */
  private static final double NECK = 0.29;

  /** How far from the picture's left edge the body goes on under it, as a share of its width. */
  private static final double BROW = 0.4;

  private DragonBody body;
  private Rectangle bodyFor;

  @Override
  public String scenery() {
    return SCENERY;
  }

  /** The painting on the stage, with the river in the part of it that nothing covers. */
  @Override
  public Rectangle frame(BossArt art, BossView view) {
    Rectangle scene = view.scene();
    int height = view.isSlim() ? scene.height : view.height();
    return around(new Rectangle(0, 0, view.width(), height), scene);
  }

  /** The painting when a film shows nothing but the valley: all of what is seen is valley then. */
  Rectangle valley(BossView view) {
    int width = view.width();
    int height = view.band().y;
    double scale = Math.max(width / (double) VALLEY_WIDE, height / (double) VALLEY_HIGH);
    double left = Math.max(0, VALLEY_WIDE * scale - width);
    double x = Math.min(left, Math.max(0, HEAD * VALLEY_WIDE * scale - width / 2.0));
    double y = (VALLEY_HIGH * scale - height) / 2;
    return new Rectangle(
        -(int) Math.round(x),
        -(int) Math.round(y),
        (int) Math.ceil(WIDE * scale),
        (int) Math.ceil(HIGH * scale));
  }

  /** Draws the valley where {@link #valley} would have it, with its corner at a place. */
  static void valley(Graphics2D g, BossArt art, Rectangle valley, int x, int y) {
    int wide = (int) Math.ceil(valley.width * VALLEY_WIDE / (double) WIDE);
    int high = (int) Math.ceil(valley.height * VALLEY_HIGH / (double) HIGH);
    art.draw(g, VALLEY, x, y, wide, high);
  }

  /** The painting so that it covers {@code all} and its river lies in {@code scene}. */
  private static Rectangle around(Rectangle all, Rectangle scene) {
    return BossFrame.of(WIDE, HIGH, RIVER, all, scene, 0.5);
  }

  /**
   * The places of the river on the stage, from its far end to the bend.
   *
   * @param full as wide as the river, for the moment in which the river turns out to be the dragon;
   *     else it swims in it, with room for its head beside the board
   */
  static List<DragonBody.Node> bed(Rectangle frame, boolean full) {
    double scale = frame.width / (double) WIDE;
    List<DragonBody.Node> bed = new ArrayList<>();
    for (int i = 0; i < BED.length - (full ? 0 : 2); i++) {
      double[] p = BED[i];
      bed.add(
          new DragonBody.Node(
              frame.x + p[0] * scale, frame.y + p[1] * scale, p[2] * scale * (full ? 0.84 : 0.62)));
    }
    return bed;
  }

  /** The same way and on with the stream, until all of it is behind the board or the card. */
  static List<DragonBody.Node> downstream(List<DragonBody.Node> bed) {
    List<DragonBody.Node> way = new ArrayList<>(bed);
    DragonBody.Node end = bed.get(bed.size() - 1);
    DragonBody.Node before = bed.get(bed.size() - 2);
    double turn = Math.atan2(end.y() - before.y(), end.x() - before.x());
    double body = DragonBody.along(bed).length();
    for (int i = 1; i <= body + 6; i++) {
      double on = i * end.thick();
      way.add(
          new DragonBody.Node(
              end.x() + Math.cos(turn) * on, end.y() + Math.sin(turn) * on, end.thick()));
    }
    return way;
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
   * @param gone how much of the body is water again, from the tail; from 1 to 2 the head goes too
   */
  static void paint(
      Graphics2D g, BossArt art, DragonBody river, double gone, double strike, double hit) {
    if (gone >= 2) return;
    fine(g);
    double all = river.length();
    double under = Math.max(0, gone - 1);
    double tail = Math.min(1, gone) * (all - 0.9) + under * 0.9;
    river.paint(g, art, tail, all, 0, DragonFigure::skin);
    // A blow: rings where its body ends now. A move that hurts: the head goes for the board.
    if (hit > 0) rings(g, river.point(tail + 0.3), hit);
    double[] neck = river.point(all);
    double lunge = Math.sin(Math.PI * strike) * neck[3] * 0.16;
    head(g, art, neck[0] + lunge, neck[1] - lunge * 0.4, neck[2], neck[3], 1 - under);
  }

  static void rings(Graphics2D g, double[] at, double t) {
    for (int i = 0; i < 2; i++) {
      double part = StudyMotion.part(t, i * 0.25, 0.75 + i * 0.25);
      if (part <= 0 || part >= 1) continue;
      double wide = at[3] * (0.6 + 1.6 * StudyMotion.settle(part));
      g.setColor(StudyUi.alpha(new Color(0xFB, 0xFA, 0xF0), 0.8 * (1 - part)));
      g.setStroke(new BasicStroke((float) Math.max(1.2, at[3] * 0.045)));
      g.draw(new Ellipse2D.Double(at[0] - wide / 2, at[1] - wide / 5, wide, wide * 0.4));
    }
  }

  static void fine(Graphics2D g) {
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
  }

  /**
   * Draws the head, seen from above.
   *
   * @param x where the body ends, under its brow
   * @param turn the direction it looks in
   * @param thick how thick the neck is
   */
  static void head(
      Graphics2D g, BossArt art, double x, double y, double turn, double thick, double alpha) {
    BufferedImage head = art.picture("dragon-head");
    if (head.getWidth() < 32 || alpha <= 0) return;
    double scale = thick / (head.getHeight() * NECK);
    int wide = (int) Math.round(head.getWidth() * scale);
    int high = (int) Math.round(head.getHeight() * scale);
    if (wide < 2 || high < 2) return;
    AffineTransform turned = AffineTransform.getTranslateInstance(x, y);
    turned.rotate(turn);
    turned.scale(scale, scale);
    turned.translate(-head.getWidth() * BROW, -head.getHeight() / 2.0);
    Composite old = g.getComposite();
    if (alpha < 1) {
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
    }
    g.drawImage(head, turned, null);
    g.setComposite(old);
  }
}
