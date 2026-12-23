package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;

/**
 * Draws Clawd, the AI Coach's little orange buddy, as blocky pixel art: a wide body with two tall
 * eyes, a stubby arm on each side and four short legs. Clawd stands on a "floor" (the top of the
 * coach buttons) and can duck behind it. Every block is snapped to whole device pixels, so the art
 * stays crisp at 125 % or 150 % display scaling too.
 *
 * <p>The art is a grid of {@link #COLUMNS} by {@link #ROWS} cells: the body spans columns 2 to 13
 * and rows 0 to 7, the arms sit beside it on rows 4 and 5, the legs fill rows 8 and 9.
 */
final class ClawdSprite {
  /** The logical size of one cell of the art. */
  static final int UNIT = 3;

  static final int COLUMNS = 16;
  static final int ROWS = 10;

  static final Color BODY = new Color(0xd7, 0x77, 0x57);
  static final Color EYE = new Color(0x17, 0x19, 0x1a);
  static final Color HEART = new Color(0xff, 0x8f, 0xa3);
  static final Color DROP = new Color(0x8c, 0xc3, 0xff);
  static final Color SPARKLE = new Color(0xff, 0xe0, 0x8a);
  static final Color BULB_BASE = new Color(0x8b, 0x95, 0x91);
  static final Color INK = new Color(0x50, 0x56, 0x60);
  static final Color GOLD = new Color(0xbe, 0x8c, 0x28);
  static final Color DROP_DEEP = new Color(0x46, 0x8c, 0xdc);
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
    /** Raised straight up beside the head: half of a wave, or scratching its head. */
    HIGH(new int[][] {{0, -2, 2, 7}}),
    /** Flung out sideways, as in a fright. */
    OUT(new int[][] {{-1, 3, 3, 2}}),
    /** Held out long and level with the eyes, pointing away from the body. */
    POINT(new int[][] {{-3, 3, 5, 2}}),
    /** Bent up at the elbow, the hand beside the head: holding a cup or a stone up. */
    LIFT(new int[][] {{0, 4, 2, 2}, {-1, 2, 2, 2}}),
    /** Raised in a slow arc, the hand turned in over the head: holding the sky in tai chi. */
    REACH(new int[][] {{0, 3, 2, 1}, {0, 0, 1, 3}, {1, -1, 1, 1}});

    final int[][] cells;

    Arm(int[][] cells) {
      this.cells = cells;
    }
  }

  /**
   * How the eyes look. Cells are {x, y, width, height} for the left eye; a glance moves both eyes
   * the same way, any other look mirrors the left eye.
   */
  enum Eyes {
    OPEN(false, new int[][] {{4, 2, 1, 2}}),
    LEFT(true, new int[][] {{3, 2, 1, 2}}),
    RIGHT(true, new int[][] {{5, 2, 1, 2}}),
    UP(false, new int[][] {{4, 1, 1, 2}}),
    UP_LEFT(true, new int[][] {{3, 1, 1, 2}}),
    DOWN(false, new int[][] {{4, 3, 1, 2}}),
    CLOSED(false, new int[][] {{4, 3, 1, 1}}),
    /** Curved shut, ^ ^. */
    HAPPY(false, new int[][] {{3, 3, 1, 1}, {4, 2, 1, 1}, {5, 3, 1, 1}}),
    WIDE(false, new int[][] {{4, 1, 1, 3}}),
    UP_RIGHT(true, new int[][] {{5, 1, 1, 2}}),
    DOWN_LEFT(true, new int[][] {{3, 3, 1, 2}}),
    DOWN_RIGHT(true, new int[][] {{5, 3, 1, 2}});

    final boolean glance;
    final int[][] cells;

    Eyes(boolean glance, int[][] cells) {
      this.glance = glance;
      this.cells = cells;
    }
  }

  /** A small sign beside Clawd's head, drawn in the same cells as Clawd. */
  enum Mark {
    NONE(null, null),
    BANG(null, new String[] {"#", "#", "#", ".", "#"}),
    HUH(null, new String[] {"##.", "..#", ".#.", "...", ".#."}),
    DOTS_1(CoachPanel.MUTED, new String[] {"#...."}),
    DOTS_2(CoachPanel.MUTED, new String[] {"#.#.."}),
    DOTS_3(CoachPanel.MUTED, new String[] {"#.#.#"}),
    Z(CoachPanel.MUTED, new String[] {"###", ".#.", "###"}),
    HEART(ClawdSprite.HEART, new String[] {"#.#", "###", ".#."}),
    SPARKLE(ClawdSprite.SPARKLE, new String[] {".#.", "#.#", ".#."}),
    SPARKLE_SMALL(ClawdSprite.SPARKLE, new String[] {"#"}),
    DROP(ClawdSprite.DROP, new String[] {".#", "##", "##"}),
    /** A light bulb; {@code +} marks its grey base. */
    BULB(CoachPanel.WARNING, new String[] {".##.", "####", "####", ".++."}),
    CONFETTI(null, null),
    /** Darker and bolder signs for a light toolbar strip (Clawd's perch in the main window). */
    BANG_BOLD(null, new String[] {"##", "##", "##", "..", "##"}),
    DOTS_INK(ClawdSprite.INK, new String[] {"#.#.#"}),
    Z_INK(ClawdSprite.INK, new String[] {"###", ".#.", "###"}),
    SPARKLE_GOLD(ClawdSprite.GOLD, new String[] {".#.", "#.#", ".#."}),
    SPARKLE_GOLD_SMALL(ClawdSprite.GOLD, new String[] {"#"}),
    DROP_DEEP(ClawdSprite.DROP_DEEP, new String[] {".#", "##", "##"});

    /** The colour, or null when the pose picks it. */
    final Color color;

    final String[] rows;

    Mark(Color color, String[] rows) {
      this.color = color;
      this.rows = rows;
    }

    boolean dots() {
      return this == DOTS_1 || this == DOTS_2 || this == DOTS_3 || this == DOTS_INK;
    }
  }

  /**
   * One frame of Clawd.
   *
   * @param lift logical pixels above the resting place; negative sinks Clawd behind the floor
   * @param shift logical pixels to the right, for a startled shake
   * @param squash a wider, one row shorter body: a crouch before and after a hop, or a slump
   * @param tuck legs pulled up while in the air
   * @param mark the sign beside the head
   * @param markColor the colour of {@link Mark#BANG} and {@link Mark#HUH}
   * @param markRise logical pixels the mark has floated up; for confetti, how far it has fallen
   */
  record Pose(
      int lift,
      int shift,
      boolean squash,
      boolean tuck,
      Arm left,
      Arm right,
      Eyes eyes,
      Mark mark,
      Color markColor,
      int markRise) {
    static final Pose REST =
        new Pose(0, 0, false, false, Arm.SIDE, Arm.SIDE, Eyes.OPEN, Mark.NONE, null, 0);

    Pose lift(int value) {
      return new Pose(value, shift, squash, tuck, left, right, eyes, mark, markColor, markRise);
    }

    Pose shift(int value) {
      return new Pose(lift, value, squash, tuck, left, right, eyes, mark, markColor, markRise);
    }

    Pose squashed() {
      return new Pose(lift, shift, true, tuck, left, right, eyes, mark, markColor, markRise);
    }

    Pose tucked() {
      return new Pose(lift, shift, squash, true, left, right, eyes, mark, markColor, markRise);
    }

    Pose arms(Arm leftArm, Arm rightArm) {
      return new Pose(
          lift, shift, squash, tuck, leftArm, rightArm, eyes, mark, markColor, markRise);
    }

    Pose eyes(Eyes value) {
      return new Pose(lift, shift, squash, tuck, left, right, value, mark, markColor, markRise);
    }

    Pose mark(Mark value) {
      return new Pose(lift, shift, squash, tuck, left, right, eyes, value, markColor, markRise);
    }

    Pose mark(Mark value, Color color) {
      return new Pose(lift, shift, squash, tuck, left, right, eyes, value, color, markRise);
    }

    Pose rise(int value) {
      return new Pose(lift, shift, squash, tuck, left, right, eyes, mark, markColor, value);
    }
  }

  private ClawdSprite() {}

  /**
   * Draws {@code pose} with the grid's left edge at {@code x} and the floor at {@code floor}, in
   * the logical coordinates of {@code graphics}. Nothing is drawn below the floor.
   *
   * @param unit the logical size of one cell
   */
  static void paint(Graphics2D graphics, int x, int floor, int unit, Pose pose) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      Origin o = origin(g, x, floor, unit, pose);
      double scale = o.scale();
      g.setTransform(new AffineTransform());
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      int cell = o.cell();
      int restLeft = o.restLeft();
      int left = o.left();
      int floorY = o.floor();
      int restTop = floorY - ROWS * cell;
      int top = o.top();
      g.clipRect(restLeft - 12 * cell, floorY - 40 * cell, (COLUMNS + 24) * cell, 40 * cell);
      drawMark(g, pose, left, top, restLeft, restTop, cell, scale);
      Cells body = new Cells(g, left, top, cell);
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
        int mirrored = pose.eyes().glance ? eye[0] + 7 : COLUMNS - eye[0] - eye[2];
        body.fill(mirrored, eye[1] + drop, eye[2], eye[3]);
      }
    } finally {
      g.dispose();
    }
  }

  /**
   * Where {@code pose} lands in device pixels when drawn at {@code x} and {@code floor}: the left
   * and top of its grid, the resting left, the floor and the size of one cell. Things Clawd holds
   * are drawn in the same cells.
   */
  static Origin origin(Graphics2D g, int x, int floor, int unit, Pose pose) {
    AffineTransform logical = g.getTransform();
    double scale = Math.max(0.5, logical.getScaleX());
    Point2D corner = logical.transform(new Point2D.Double(x, floor), null);
    int cell = Math.max(1, (int) Math.round(unit * scale));
    int restLeft = (int) Math.round(corner.getX());
    int floorY = (int) Math.round(corner.getY());
    int left = restLeft + (int) Math.round(pose.shift() * scale);
    int top = floorY - ROWS * cell - (int) Math.round(pose.lift() * scale);
    return new Origin(left, top, restLeft, floorY, cell, scale);
  }

  /** A pose's place in device pixels; see {@link #origin}. */
  record Origin(int left, int top, int restLeft, int floor, int cell, double scale) {}

  /**
   * The sign sits beside the head on the side of the board, clear of a raised arm, and floats up
   * when it rises; thought dots sit above the head, a sweat drop on its far top corner.
   */
  private static void drawMark(
      Graphics2D g,
      Pose pose,
      int left,
      int top,
      int restLeft,
      int restTop,
      int cell,
      double scale) {
    Mark mark = pose.mark();
    if (mark == Mark.NONE) {
      return;
    }
    int rise = (int) Math.round(pose.markRise() * scale);
    if (mark == Mark.CONFETTI) {
      confetti(g, restLeft, restTop, cell, rise);
      return;
    }
    Color color = mark.color != null ? mark.color : pose.markColor();
    int height = mark.rows.length;
    int markLeft = left - 4 * cell - cell * mark.rows[0].length();
    int markTop = top + 4 * cell - cell * height - rise;
    if (mark.dots()) {
      markLeft = left + 6 * cell;
      markTop = top - 2 * cell;
    } else if (mark == Mark.DROP || mark == Mark.DROP_DEEP) {
      markLeft = left + (COLUMNS - 1) * cell;
      markTop = top - cell - rise;
    }
    for (int row = 0; row < height; row++) {
      String line = mark.rows[row];
      for (int column = 0; column < line.length(); column++) {
        char c = line.charAt(column);
        if (c == '#' || c == '+') {
          g.setColor(c == '+' ? BULB_BASE : color == null ? CoachPanel.WARNING : color);
          g.fillRect(markLeft + column * cell, markTop + row * cell, cell, cell);
        }
      }
    }
  }

  /**
   * A short shower of coloured bits that starts at most five cells above Clawd's resting head and
   * falls behind the floor; {@code fall} is how far it has fallen.
   */
  private static void confetti(Graphics2D g, int left, int restTop, int cell, int fall) {
    int[][] bits = {
      {-3, -2}, {0, -4}, {4, -1}, {8, -4}, {12, -2}, {16, -4}, {-1, -5}, {6, -5}, {14, -5}, {2, -3},
      {10, -3}, {18, -1}
    };
    int bit = Math.max(1, (int) Math.round(cell * 2 / 3.0));
    for (int i = 0; i < bits.length; i++) {
      g.setColor(CONFETTI[i % CONFETTI.length]);
      int sway = (i % 2 == 0 ? 1 : -1) * ((fall / Math.max(1, cell)) % 2) * bit;
      g.fillRect(left + bits[i][0] * cell + sway, restTop + bits[i][1] * cell + fall, bit, bit);
    }
  }

  /** Fills whole cells of the grid at a device-pixel origin. */
  private record Cells(Graphics2D g, int left, int top, int cell) {
    void fill(int x, int y, int width, int height) {
      g.fillRect(left + x * cell, top + y * cell, width * cell, height * cell);
    }
  }
}
