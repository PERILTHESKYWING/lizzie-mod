package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;

/**
 * What Clawd can hold in Grill Me's scenes: a pixel sword in three positions, drawn in Clawd's own
 * cells so it lines up with his arms, and a Go stone held over his head. Drawn after {@link
 * ClawdSprite#paint} with the same arguments.
 */
final class ClawdProps {
  enum Prop {
    NONE,
    /** Held straight up in the right hand. */
    SWORD_UP,
    /** Thrust forward, level, from the right hand. */
    SWORD_FORWARD,
    /** Pointing down and forward after a slash. */
    SWORD_DOWN,
    /** A black stone held over the head in both hands. */
    BLACK_STONE,
    /** A white stone held over the head in both hands. */
    WHITE_STONE
  }

  static final Color BLADE = new Color(0xf4, 0xf8, 0xfc);
  static final Color STEEL = new Color(0xa9, 0xbc, 0xd2);
  static final Color GUARD = new Color(0xf2, 0xb5, 0x3a);
  static final Color GRIP = new Color(0x6b, 0x4a, 0x2f);

  /** Cells of each sword position: {x, y, width, height, colour index}. */
  private static final int[][] SWORD_UP = {
    {14, -13, 1, 1, 0},
    {14, -12, 1, 8, 0},
    {15, -12, 1, 8, 1},
    {12, -4, 6, 1, 2},
    {14, -3, 2, 1, 3}
  };

  private static final int[][] SWORD_FORWARD = {
    {19, 1, 1, 6, 2},
    {20, 3, 9, 1, 0},
    {20, 4, 9, 1, 1},
    {29, 3, 1, 1, 0}
  };

  private static final int[][] SWORD_DOWN = {
    {16, 6, 1, 1, 3},
    {17, 5, 1, 3, 2},
    {18, 7, 2, 1, 0},
    {19, 8, 2, 1, 0},
    {20, 9, 2, 1, 1},
    {21, 10, 2, 1, 1},
    {22, 11, 1, 1, 0}
  };

  private static final Color[] COLORS = {BLADE, STEEL, GUARD, GRIP};

  private ClawdProps() {}

  /**
   * Draws {@code prop} for Clawd painted at {@code x}, {@code floor} with {@code unit} cells in
   * {@code pose}.
   */
  static void paint(
      Graphics2D graphics, int x, int floor, int unit, ClawdSprite.Pose pose, Prop prop) {
    if (prop == null || prop == Prop.NONE) {
      return;
    }
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      AffineTransform logical = g.getTransform();
      double scale = Math.max(0.5, logical.getScaleX());
      Point2D corner = logical.transform(new Point2D.Double(x, floor), null);
      int cell = Math.max(1, (int) Math.round(unit * scale));
      int left = (int) Math.round(corner.getX()) + (int) Math.round(pose.shift() * scale);
      int top =
          (int) Math.round(corner.getY())
              - ClawdSprite.ROWS * cell
              - (int) Math.round(pose.lift() * scale);
      if (prop == Prop.BLACK_STONE || prop == Prop.WHITE_STONE) {
        g.setTransform(logical);
        double radius = unit * 3.4;
        double cx = x + pose.shift() + ClawdSprite.COLUMNS * unit / 2.0;
        double cy = floor - ClawdSprite.ROWS * unit - pose.lift() - unit * 1.6 - radius * 0.6;
        GrillMeStyle.paintStone(
            g,
            (int) Math.round(cx),
            (int) Math.round(cy),
            (int) Math.round(radius),
            prop == Prop.BLACK_STONE);
        return;
      }
      g.setTransform(new AffineTransform());
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      for (int[] block : cells(prop)) {
        g.setColor(COLORS[block[4]]);
        g.fillRect(left + block[0] * cell, top + block[1] * cell, block[2] * cell, block[3] * cell);
      }
    } finally {
      g.dispose();
    }
  }

  /** The prop's cells, for the sword positions; empty for the rest. */
  static int[][] cells(Prop prop) {
    switch (prop) {
      case SWORD_UP:
        return SWORD_UP;
      case SWORD_FORWARD:
        return SWORD_FORWARD;
      case SWORD_DOWN:
        return SWORD_DOWN;
      default:
        return new int[0][];
    }
  }

  /** The right arm that holds the prop. */
  static ClawdSprite.Arm arm(Prop prop) {
    switch (prop) {
      case SWORD_UP:
        return ClawdSprite.Arm.HIGH;
      case SWORD_FORWARD:
        return ClawdSprite.Arm.POINT;
      case SWORD_DOWN:
        return ClawdSprite.Arm.DOWN;
      case BLACK_STONE:
      case WHITE_STONE:
        return ClawdSprite.Arm.UP;
      default:
        return ClawdSprite.Arm.SIDE;
    }
  }
}
