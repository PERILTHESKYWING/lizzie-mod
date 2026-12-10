package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;

/**
 * What Clawd holds or stands on in the main window, drawn in his own cells after {@link
 * ClawdSprite#paint} with the same arguments so it lines up with his hands: a tea cup, a scroll, a
 * broom, a seal stamp and the seal it leaves, a Go stone and a small cloud. Each look is a grid of
 * characters; a letter picks the colour.
 */
final class ClawdKit {
  /** A celadon cup: body, its shaded side and the pale rim. */
  static final Color CUP = new Color(0x82, 0xb6, 0xa0);

  static final Color CUP_SHADE = new Color(0x52, 0x80, 0x6e);
  static final Color CUP_RIM = new Color(0xe1, 0xf0, 0xe8);
  static final Color STEAM = new Color(0x9a, 0xa6, 0xb2);
  static final Color PAPER = new Color(0xf6, 0xef, 0xdc);
  static final Color INK = new Color(0x4a, 0x4f, 0x57);
  static final Color WOOD = new Color(0x9a, 0x67, 0x3c);
  static final Color WOOD_DARK = new Color(0x6b, 0x4a, 0x2f);
  static final Color STRAW = new Color(0xd9, 0xb4, 0x62);
  static final Color STRAW_SHADE = new Color(0xa8, 0x7e, 0x30);
  static final Color SEAL = new Color(0xb8, 0x3b, 0x2e);
  static final Color STONE_BLACK = new Color(0x22, 0x23, 0x27);
  static final Color STONE_BLACK_LIT = new Color(0x5c, 0x5e, 0x66);
  static final Color STONE_WHITE = new Color(0xf7, 0xf6, 0xf1);
  static final Color STONE_WHITE_SHADE = new Color(0xcf, 0xcc, 0xc2);
  static final Color STONE_WHITE_RIM = new Color(0x60, 0x5f, 0x5a);
  static final Color SEAL_PAPER = new Color(0xfb, 0xf6, 0xee);
  static final Color CLOUD = new Color(0xff, 0xff, 0xff);
  static final Color CLOUD_SHADE = new Color(0xbe, 0xd6, 0xf0);
  static final Color CLOUD_EDGE = new Color(0x78, 0xa0, 0xd2);

  /**
   * A look: rows of cells from {@code (x, y)} in Clawd's grid. {@code .} is empty; the other
   * characters are colours (see {@link #color}). Rows below the floor are not drawn.
   */
  private record Art(int x, int y, boolean onFloor, String... rows) {
    Art(int x, int y, String... rows) {
      this(x, y, false, rows);
    }
  }

  /**
   * The red seal the stamp leaves on the floor beside Clawd; it stays put while he moves. Cut in
   * white like a real seal, with the character 上 ("excellent") rather than a frame, which read as a
   * target.
   */
  private static final Art SEAL_MARK =
      new Art(16, 4, true, "rrrrrr", "rrqrrr", "rrqqrr", "rrqrrr", "rqqqqr", "rrrrrr");

  enum Kit {
    NONE(),
    /** A cup in the raised right hand ({@link ClawdSprite.Arm#LIFT}), steam curling up. */
    CUP_STEAM_A(
        new Art(14, -5, "..s...", "...s..", "..s...", "hhhhh.", "ccccCC", ".ccC.C", ".cCC..")),
    CUP_STEAM_B(
        new Art(14, -5, "...s..", "..s...", "...s..", "hhhhh.", "ccccCC", ".ccC.C", ".cCC..")),
    /** The cup at his face, a sip. */
    CUP_SIP(new Art(10, 2, "hhhhh", "ccccC", ".ccC.", ".cCC.")),
    /** A scroll held open in front of him, written in lines. */
    SCROLL(
        new Art(
            0,
            4,
            "w..............w",
            "wpippiippipipppw",
            "wppppppppppppppw",
            "wpipiippipppiipw",
            "w..............w")),
    /** The scroll rolled up, across his hands. */
    SCROLL_SHUT(new Art(0, 5, "wwwwwwwwwwwwwwww")),
    /** A broom in the lowered right hand, bristles on the floor. */
    BROOM_A(new Art(15, 3, "w.....", ".w....", ".w....", "..w...", "yYyyYy", "yYyyYy", "yYyyYy")),
    BROOM_B(
        new Art(
            15, 3, "w......", ".w.....", "..w....", "..w....", ".yYyyYy", ".yYyyYy", ".yYyyYy")),
    /** A seal stamp raised in the right hand ({@link ClawdSprite.Arm#HIGH}). */
    STAMP_UP(new Art(13, -6, ".WW.", "wwww", "wwww", "rrrr")),
    /** The stamp pressed onto the floor beside him. */
    STAMP_DOWN(new Art(16, 5, ".WW.", "wwww", "wwww", "rrrr")),
    /** The stamp raised again over the red seal it left. */
    STAMP_UP_SEAL(new Art(13, -6, ".WW.", "wwww", "wwww", "rrrr"), SEAL_MARK),
    /** The seal alone. */
    SEAL(SEAL_MARK),
    /** A black or a white stone held up in the right hand; {@code rise} lifts it into the air. */
    STONE_BLACK(new Art(14, -3, ".kkk.", "kKkkk", "kkkkk", "kkkkk", ".kkk.")),
    STONE_WHITE(new Art(14, -3, ".ggg.", "goooO", "goooO", "gOOOg", ".ggg.")),
    /** A small cloud under his feet; he rises with it. */
    CLOUD(
        new Art(
            -2,
            5,
            ".........eeee........",
            "...eee..e####e..eee..",
            "..e###ee######ee###e.",
            ".e#################e.",
            "e###################e",
            "e~~~~~~~~~~~~~~~~~~~e",
            ".eeeeeeeeeeeeeeeeeee."));

    private final Art[] art;

    Kit(Art... art) {
      this.art = art;
    }

    /** Whether {@code rise} lifts the look: a stone Clawd tosses. */
    boolean tossed() {
      return this == STONE_BLACK || this == STONE_WHITE;
    }
  }

  private ClawdKit() {}

  /**
   * Draws {@code kit} for {@code pose} drawn at {@code x} and {@code floor}; {@code rise} lifts a
   * held stone by that many cells, as when Clawd tosses it.
   */
  static void paint(
      Graphics2D graphics, int x, int floor, int unit, ClawdSprite.Pose pose, Kit kit, int rise) {
    if (kit == null || kit == Kit.NONE) {
      return;
    }
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      ClawdSprite.Origin o = ClawdSprite.origin(g, x, floor, unit, pose);
      g.setTransform(new AffineTransform());
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
      int cell = o.cell();
      g.clipRect(o.restLeft() - 12 * cell, o.floor() - 40 * cell, 48 * cell, 40 * cell);
      int drop = pose.squash() ? 1 : 0;
      for (Art art : kit.art) {
        boolean onFloor = art.onFloor();
        int left = (onFloor ? o.restLeft() : o.left()) + art.x() * cell;
        int top =
            (onFloor ? o.floor() - ClawdSprite.ROWS * cell : o.top())
                + (art.y() + (onFloor ? 0 : drop) - (kit.tossed() ? rise : 0)) * cell;
        for (int row = 0; row < art.rows().length; row++) {
          String line = art.rows()[row];
          for (int col = 0; col < line.length(); col++) {
            Color color = color(line.charAt(col));
            if (color != null) {
              g.setColor(color);
              g.fillRect(left + col * cell, top + row * cell, cell, cell);
            }
          }
        }
      }
    } finally {
      g.dispose();
    }
  }

  static Color color(char c) {
    switch (c) {
      case 'c':
        return CUP;
      case 'h':
        return CUP_RIM;
      case 'C':
        return CUP_SHADE;
      case 's':
        return STEAM;
      case 'p':
        return PAPER;
      case 'i':
        return INK;
      case 'w':
        return WOOD;
      case 'W':
        return WOOD_DARK;
      case 'y':
        return STRAW;
      case 'Y':
        return STRAW_SHADE;
      case 'r':
        return SEAL;
      case 'k':
        return STONE_BLACK;
      case 'K':
        return STONE_BLACK_LIT;
      case 'o':
        return STONE_WHITE;
      case 'O':
        return STONE_WHITE_SHADE;
      case 'g':
        return STONE_WHITE_RIM;
      case 'q':
        return SEAL_PAPER;
      case 'e':
        return CLOUD_EDGE;
      case '#':
        return CLOUD;
      case '~':
        return CLOUD_SHADE;
      default:
        return null;
    }
  }
}
