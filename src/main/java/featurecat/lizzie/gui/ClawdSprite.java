package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;

/**
 * Draws Clawd, the AI Coach's little orange buddy, as blocky pixel art: a wide body with two tall
 * eyes, a stubby arm on each side and four short legs. Clawd stands behind a "floor" (the top of
 * the coach buttons) that hides its legs until it hops. Every block is snapped to whole device
 * pixels, so the art stays crisp at 125 % or 150 % display scaling too.
 *
 * <p>The art is a grid of {@link #COLUMNS} by {@link #ROWS} cells: the body spans columns 2 to 13
 * and rows 0 to 7, the arms sit beside it on rows 4 and 5, the legs fill rows 8 and 9.
 */
final class ClawdSprite {
  /** The logical size of one cell of the art. */
  static final int UNIT = 3;

  static final int COLUMNS = 16;
  static final int ROWS = 10;

  /** The rows hidden behind the floor at rest: the legs. */
  static final int HIDDEN_ROWS = 2;

  static final Color BODY = new Color(0xd7, 0x77, 0x57);
  static final Color EYE = new Color(0x17, 0x19, 0x1a);
  static final Color HEART = new Color(0xff, 0x8f, 0xa3);
  static final Color DROP = new Color(0x8c, 0xc3, 0xff);
  static final Color SPARKLE = new Color(0xff, 0xe0, 0x8a);
  static final Color BULB_BASE = new Color(0x8b, 0x95, 0x91);
  private static final Color[] CONFETTI = {
    new Color(0x5f, 0xd3, 0xa5),
    new Color(0xf2, 0xc1, 0x4e),
    new Color(0x79, 0xb8, 0xff),
    new Color(0xff, 0x8f, 0xa3),
    new Color(0xd7, 0x77, 0x57)
  };

  /** Where an arm points. Cells are {x, y, width, height} for the left arm. */
  enum Arm {
    SIDE(new int[][] {{0, 4, 2, 2}}),
    DOWN(new int[][] {{0, 5, 2, 2}}),
    /** Raised up and out, as in a cheer. */
    UP(new int[][] {{0, 3, 2, 2}, {-1, 1, 2, 2}, {-2, -1, 2, 2}}),
    /** Raised straight up beside the head: the other half of a wave. */
    HIGH(new int[][] {{0, -2, 2, 7}}),
    /** Held out flat, pointing away from the body. */
    POINT(new int[][] {{-2, 4, 4, 2}});

    final int[][] cells;

    Arm(int[][] cells) {
      this.cells = cells;
    }
  }

  /** How the eyes look. Cells are {x, y, width, height} for the left eye. */
  enum Eyes {
    OPEN(new int[][] {{4, 2, 1, 2}}),
    LEFT(new int[][] {{3, 2, 1, 2}}),
    RIGHT(new int[][] {{5, 2, 1, 2}}),
    UP(new int[][] {{4, 1, 1, 2}}),
    DOWN(new int[][] {{4, 3, 1, 2}}),
    CLOSED(new int[][] {{4, 3, 1, 1}}),
    /** Curved shut, ^ ^. */
    HAPPY(new int[][] {{3, 3, 1, 1}, {4, 2, 1, 1}, {5, 3, 1, 1}}),
    WIDE(new int[][] {{4, 1, 1, 3}});

    final int[][] cells;

    Eyes(int[][] cells) {
      this.cells = cells;
    }
  }

  /** A small sign beside Clawd's head. */
  enum Mark {
    NONE(null, null),
    BANG(null, new String[] {"##", "##", "##", "##", "..", "##"}),
    HUH(null, new String[] {".##.", "#..#", "..#.", ".#..", "....", ".#.."}),
    DOTS_1(CoachPaint.FAINT, new String[] {"#...."}),
    DOTS_2(CoachPaint.FAINT, new String[] {"#.#.."}),
    DOTS_3(CoachPaint.FAINT, new String[] {"#.#.#"}),
    Z(CoachPaint.FAINT, new String[] {"####", "..#.", ".#..", "####"}),
    HEART(ClawdSprite.HEART, new String[] {".#.#.", "#####", ".###.", "..#.."}),
    SPARKLE(ClawdSprite.SPARKLE, new String[] {"..#..", "..#..", "##.##", "..#..", "..#.."}),
    SPARKLE_SMALL(ClawdSprite.SPARKLE, new String[] {".#.", "#.#", ".#."}),
    DROP(ClawdSprite.DROP, new String[] {".#.", "###", "###", ".#."}),
    /** A light bulb; {@code +} marks its grey base. */
    BULB(CoachPanel.WARNING, new String[] {".###.", "#####", "#####", ".###.", ".+++.", "..+.."}),
    CONFETTI(null, null);

    /** The colour, or null when the pose picks it. */
    final Color color;

    final String[] rows;

    Mark(Color color, String[] rows) {
      this.color = color;
      this.rows = rows;
    }
  }

  /**
   * One frame of Clawd.
   *
   * @param lift logical pixels above the resting place; negative sinks Clawd behind the floor
   * @param squash a wider, one row shorter body, for the crouch before and after a hop
   * @param tuck legs pulled up while in the air
   * @param mark the sign beside the head
   * @param markColor the colour of {@link Mark#BANG} and {@link Mark#HUH}
   * @param markRise logical pixels the mark has floated up; for confetti, how far it has fallen
   */
  record Pose(
      int lift,
      boolean squash,
      boolean tuck,
      Arm left,
      Arm right,
      Eyes eyes,
      Mark mark,
      Color markColor,
      int markRise) {
    static final Pose REST =
        new Pose(0, false, false, Arm.SIDE, Arm.SIDE, Eyes.OPEN, Mark.NONE, null, 0);

    Pose lift(int value) {
      return new Pose(value, squash, tuck, left, right, eyes, mark, markColor, markRise);
    }

    Pose squashed() {
      return new Pose(lift, true, tuck, left, right, eyes, mark, markColor, markRise);
    }

    Pose tucked() {
      return new Pose(lift, squash, true, left, right, eyes, mark, markColor, markRise);
    }

    Pose arms(Arm leftArm, Arm rightArm) {
      return new Pose(lift, squash, tuck, leftArm, rightArm, eyes, mark, markColor, markRise);
    }

    Pose eyes(Eyes value) {
      return new Pose(lift, squash, tuck, left, right, value, mark, markColor, markRise);
    }

    Pose mark(Mark value) {
      return new Pose(lift, squash, tuck, left, right, eyes, value, markColor, markRise);
    }

    Pose mark(Mark value, Color color) {
      return new Pose(lift, squash, tuck, left, right, eyes, value, color, markRise);
    }

    Pose rise(int value) {
      return new Pose(lift, squash, tuck, left, right, eyes, mark, markColor, value);
    }
  }

  private ClawdSprite() {}

  /**
   * Draws {@code pose} with the grid's left edge at {@code x} and the floor at {@code floor}, in
   * the logical coordinates of {@code graphics}. Nothing of Clawd is drawn below the floor.
   *
   * @param unit the logical size of one cell
   */
  static void paint(Graphics2D graphics, int x, int floor, int unit, Pose pose) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      AffineTransform logical = g.getTransform();
      double scale = Math.max(0.5, logical.getScaleX());
      Point2D corner = logical.transform(new Point2D.Double(x, floor), null);
      g.setTransform(new AffineTransform());
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      int cell = Math.max(1, (int) Math.round(unit * scale));
      int left = (int) Math.round(corner.getX());
      int floorY = (int) Math.round(corner.getY());
      int top = floorY - (int) Math.round(pose.lift() * scale) - (ROWS - HIDDEN_ROWS) * cell;
      Cells body = new Cells(g, left, top, cell);
      g.clipRect(left - 12 * cell, floorY - 40 * cell, (COLUMNS + 24) * cell, 40 * cell);
      drawMark(g, pose, left, top, cell, scale);
      int drop = pose.squash() ? 1 : 0;
      g.setColor(BODY);
      if (pose.squash()) {
        body.fill(1, 1, 14, 7);
      } else {
        body.fill(2, 0, 12, 8);
      }
      for (int[] arm : pose.left().cells) {
        body.fill(arm[0] - drop, arm[1] + drop, arm[2], arm[3]);
      }
      for (int[] arm : pose.right().cells) {
        body.fill(COLUMNS - arm[0] - arm[2] + drop, arm[1] + drop, arm[2], arm[3]);
      }
      int legHeight = pose.tuck() ? 1 : 2;
      for (int legX : new int[] {3, 5, 10, 12}) {
        body.fill(legX, 8, 1, legHeight);
      }
      g.setColor(EYE);
      for (int[] eye : pose.eyes().cells) {
        body.fill(eye[0], eye[1] + drop, eye[2], eye[3]);
        // The right eye mirrors the left one around the body's middle, keeping its gaze.
        int mirrored =
            pose.eyes() == Eyes.LEFT || pose.eyes() == Eyes.RIGHT
                ? eye[0] + 7
                : COLUMNS - eye[0] - eye[2];
        body.fill(mirrored, eye[1] + drop, eye[2], eye[3]);
      }
    } finally {
      g.dispose();
    }
  }

  /**
   * The sign sits up and to the left of the head, toward the board, and floats up when it rises.
   */
  private static void drawMark(Graphics2D g, Pose pose, int left, int top, int cell, double scale) {
    Mark mark = pose.mark();
    if (mark == Mark.NONE) {
      return;
    }
    int small = Math.max(1, (int) Math.round(cell * 2 / 3.0));
    int rise = (int) Math.round(pose.markRise() * scale);
    if (mark == Mark.CONFETTI) {
      confetti(g, left, top, cell, small, rise);
      return;
    }
    Color color = mark.color != null ? mark.color : pose.markColor();
    int height = mark.rows.length;
    int markLeft = left - 3 * cell - small * mark.rows[0].length();
    int markTop = top + cell - small * height - rise;
    if (mark == Mark.DOTS_1 || mark == Mark.DOTS_2 || mark == Mark.DOTS_3) {
      // Thought dots float just above the head, like a typing indicator.
      markLeft = left + 7 * cell;
      markTop = top - small * 3;
    }
    for (int row = 0; row < height; row++) {
      String line = mark.rows[row];
      for (int column = 0; column < line.length(); column++) {
        char c = line.charAt(column);
        if (c == '#' || c == '+') {
          g.setColor(c == '+' ? BULB_BASE : color == null ? CoachPanel.WARNING : color);
          g.fillRect(markLeft + column * small, markTop + row * small, small, small);
        }
      }
    }
  }

  /** A short shower of coloured bits around Clawd; {@code fall} is how far they have fallen. */
  private static void confetti(Graphics2D g, int left, int top, int cell, int bit, int fall) {
    int[][] bits = {
      {-3, -4}, {1, -7}, {5, -3}, {9, -6}, {13, -4}, {17, -7}, {-1, -10}, {7, -10}, {15, -10},
      {3, -12}, {11, -12}
    };
    for (int i = 0; i < bits.length; i++) {
      g.setColor(CONFETTI[i % CONFETTI.length]);
      int sway = (i % 2 == 0 ? 1 : -1) * ((fall / Math.max(1, cell)) % 2) * bit;
      g.fillRect(left + bits[i][0] * cell + sway, top + bits[i][1] * bit + fall, bit, bit);
    }
  }

  /** Fills whole cells of the grid at a device-pixel origin. */
  private record Cells(Graphics2D g, int left, int top, int cell) {
    void fill(int x, int y, int width, int height) {
      g.fillRect(left + x * cell, top + y * cell, width * cell, height * cell);
    }
  }
}
