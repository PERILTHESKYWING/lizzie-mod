package featurecat.lizzie.gui;

import featurecat.lizzie.gui.ClawdScene.Frame;
import featurecat.lizzie.gui.ClawdScene.Rig;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Draws what some of Clawd's scenes add around him, in the same blocky cells as Clawd: his arm
 * reaching down to the board, the little catapult and the cloud he rides. The catapult and the arm
 * go behind him, the cloud in front, so his feet sink into it.
 */
final class ClawdRigs {
  static final Color WOOD = new Color(0xb0, 0x7a, 0x45);
  static final Color WOOD_LIGHT = new Color(0xd2, 0x9c, 0x5e);
  static final Color WOOD_DARK = new Color(0x6b, 0x4a, 0x2f);
  static final Color IRON = new Color(0x5d, 0x66, 0x70);
  static final Color IRON_LIGHT = new Color(0x9a, 0xa6, 0xb2);
  static final Color CLOUD = new Color(0xfb, 0xfd, 0xff);
  static final Color CLOUD_SHADE = new Color(0xcd, 0xe2, 0xf6);
  static final Color CLOUD_EDGE = new Color(0xa8, 0xc8, 0xe8);

  /** The cloud, row by row from its top: {@code #} white, {@code ~} its shaded underside. */
  static final String[] CLOUD_CELLS = {
    ".....####.......",
    "..#######..###..",
    ".##############.",
    "################",
    "~##############~",
    ".~~~~~~~~~~~~~~."
  };

  /** A wheel, 4 cells across; {@code +} is its hub. */
  private static final String[] WHEEL = {".##.", "#+.#", "#.+#", ".##."};

  private static final String[] WHEEL_TURNED = {".##.", "#.+#", "#+.#", ".##."};

  private ClawdRigs() {}

  /** The parts behind Clawd: the reaching arm and the catapult. */
  static void paintBehind(Graphics2D graphics, Frame f) {
    Rig rig = f.rig();
    if (!rig.reaching() && !rig.catapult()) {
      return;
    }
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      double c = f.cell();
      if (rig.reaching()) {
        g.setColor(ClawdSprite.BODY);
        fill(g, rig.reachX(), rig.reachTop(), rig.reachX() + 2 * c, rig.reachBottom());
      }
      if (rig.catapult()) {
        paintCatapult(g, rig, c);
      }
    } finally {
      g.dispose();
    }
  }

  /** The parts in front of Clawd: the cloud under his feet. */
  static void paintFront(Graphics2D graphics, Frame f) {
    Rig rig = f.rig();
    if (!rig.cloud()) {
      return;
    }
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      double c = f.cell();
      double left = rig.cloudX();
      double top = rig.cloudY();
      for (int row = 0; row < CLOUD_CELLS.length; row++) {
        String cells = CLOUD_CELLS[row];
        for (int col = 0; col < cells.length(); col++) {
          char cell = cells.charAt(col);
          if (cell == '.') {
            continue;
          }
          g.setColor(cell == '~' ? CLOUD_SHADE : CLOUD);
          fill(g, left + col * c, top + row * c, left + (col + 1) * c, top + (row + 1) * c);
        }
      }
      // A thin edge under it, so the white reads on a pale board too.
      g.setColor(CLOUD_EDGE);
      double edge = Math.max(1, c * 0.25);
      double bottom = top + CLOUD_CELLS.length * c;
      fill(g, left + 2 * c, bottom, left + (CLOUD_CELLS[0].length() - 2) * c, bottom + edge);
    } finally {
      g.dispose();
    }
  }

  /**
   * The catapult: a wooden cart on two wheels, an A-frame holding the arm's pivot, and the arm with
   * its cup, all in cells. Its art throws to the right and is mirrored to throw left.
   */
  private static void paintCatapult(Graphics2D g, Rig rig, double c) {
    Cells pen = new Cells(rig.catapultX(), rig.catapultFloor(), c, rig.catapultLeft());
    // Wheels turn as it rolls.
    boolean turned = Math.floorMod((long) Math.floor(rig.catapultX() / (c * 1.5)), 2L) == 1;
    String[] wheel = turned ? WHEEL_TURNED : WHEEL;
    for (int left : new int[] {1, 7}) {
      for (int row = 0; row < wheel.length; row++) {
        for (int col = 0; col < wheel[row].length(); col++) {
          char cell = wheel[row].charAt(col);
          if (cell == '.') {
            continue;
          }
          g.setColor(cell == '+' ? IRON_LIGHT : IRON);
          pen.fill(g, left + col, 3 - row, 1, 1);
        }
      }
    }
    // The base and the A-frame.
    g.setColor(WOOD_DARK);
    pen.fill(g, 0, 3, CATAPULT_CELLS, 1);
    g.setColor(WOOD);
    pen.fill(g, 0, 4, CATAPULT_CELLS, 1);
    g.setColor(WOOD_DARK);
    pen.line(g, 6, 5, ClawdStoneScenes.PIVOT_X - 0.5, ClawdStoneScenes.PIVOT_Y - 0.5);
    pen.line(g, 10.5, 5, ClawdStoneScenes.PIVOT_X - 0.5, ClawdStoneScenes.PIVOT_Y - 0.5);
    // The arm, from the pivot to the cup.
    double a = Math.toRadians(rig.catapultAngle());
    double dx = Math.cos(a);
    double dy = -Math.sin(a); // cells count up from the floor
    double px = ClawdStoneScenes.PIVOT_X - 0.5;
    double py = ClawdStoneScenes.PIVOT_Y - 0.5;
    double length = ClawdStoneScenes.CATAPULT_ARM;
    double ex = px + dx * length;
    double ey = py + dy * length;
    g.setColor(WOOD_LIGHT);
    pen.line(g, px, py, ex, ey);
    // The cup: a little bowl at the end, open on the side the stone sits (up while the arm rests
    // on the frame, forward at the end of the throw), as ClawdStoneScenes.inCup has it.
    double ox = -Math.sin(a);
    double oy = -Math.cos(a);
    g.setColor(WOOD_DARK);
    for (double k = -1; k <= 1; k += 0.5) {
      pen.dot(g, ex + dx * k, ey + dy * k);
    }
    pen.dot(g, ex + dx * 1.3 + ox, ey + dy * 1.3 + oy);
    pen.dot(g, ex - dx * 1.3 + ox, ey - dy * 1.3 + oy);
    g.setColor(IRON);
    pen.dot(g, px, py);
  }

  private static final int CATAPULT_CELLS = (int) ClawdStoneScenes.CATAPULT_WIDTH;

  /** Fills from (x0, y0) to (x1, y1), with edges on whole pixels so cells meet without gaps. */
  private static void fill(Graphics2D g, double x0, double y0, double x1, double y1) {
    int left = (int) Math.round(Math.min(x0, x1));
    int top = (int) Math.round(Math.min(y0, y1));
    int right = (int) Math.round(Math.max(x0, x1));
    int bottom = (int) Math.round(Math.max(y0, y1));
    if (right > left && bottom > top) {
      g.fillRect(left, top, right - left, bottom - top);
    }
  }

  /**
   * Cells of the catapult's art, counted from its frame's left (or right, mirrored) and up from its
   * floor: cell (i, j) spans i to i + 1 across and j to j + 1 up.
   */
  private static final class Cells {
    private final double originX;
    private final double floor;
    private final double c;
    private final boolean mirrored;

    Cells(double frameX, double floor, double c, boolean mirrored) {
      this.originX = mirrored ? frameX + ClawdStoneScenes.CATAPULT_WIDTH * c : frameX;
      this.floor = floor;
      this.c = c;
      this.mirrored = mirrored;
    }

    void fill(Graphics2D g, double i, double j, double width, double height) {
      double x0 = mirrored ? originX - (i + width) * c : originX + i * c;
      ClawdRigs.fill(g, x0, floor - (j + height) * c, x0 + width * c, floor - j * c);
    }

    /** The cell under a point given in cells. */
    void dot(Graphics2D g, double i, double j) {
      fill(g, Math.floor(i), Math.floor(j), 1, 1);
    }

    /** A line of cells from one point to another, one cell thick. */
    void line(Graphics2D g, double i0, double j0, double i1, double j1) {
      double length = Math.hypot(i1 - i0, j1 - j0);
      int steps = Math.max(1, (int) Math.ceil(length * 3));
      for (int k = 0; k <= steps; k++) {
        double u = k / (double) steps;
        dot(g, i0 + (i1 - i0) * u, j0 + (j1 - j0) * u);
      }
    }
  }
}
