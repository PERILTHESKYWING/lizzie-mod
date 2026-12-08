package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.Stone;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CandidateGlowTest {
  private static final int SQUARE = 40;
  private static final int RADIUS = SQUARE / 2;
  private static final float CYAN = 0.5f;

  private int savedWidth;
  private int savedHeight;

  @BeforeEach
  void useNineteenLines() {
    savedWidth = Board.boardWidth;
    savedHeight = Board.boardHeight;
    Board.boardWidth = 19;
    Board.boardHeight = 19;
  }

  @AfterEach
  void restoreBoardSize() {
    Board.boardWidth = savedWidth;
    Board.boardHeight = savedHeight;
  }

  @Test
  void theBestMoveGlowsBrightestAndOthersByTheirShareOfTheSearch() {
    assertEquals(1f, CandidateGlow.strength(true, 0));
    assertEquals(CandidateGlow.RUNNER_UP_STRENGTH, CandidateGlow.strength(false, 1), 1e-6);
    assertEquals(CandidateGlow.MIN_STRENGTH, CandidateGlow.strength(false, 0), 1e-6);
    assertEquals(CandidateGlow.MIN_STRENGTH, CandidateGlow.strength(false, Double.NaN), 1e-6);
    float half = CandidateGlow.strength(false, 0.5);
    assertTrue(half < (CandidateGlow.MIN_STRENGTH + CandidateGlow.RUNNER_UP_STRENGTH) / 2);
    float previous = 0;
    for (double share = 0; share <= 1; share += 0.05) {
      float strength = CandidateGlow.strength(false, share);
      assertTrue(strength >= previous, "never dimmer for more visits: " + share);
      assertTrue(strength < 1f, "only the best move glows fully");
      previous = strength;
    }
  }

  @Test
  void bloomEasesOutAndClamps() {
    assertEquals(0, CandidateGlow.easeOut(-1));
    assertEquals(0, CandidateGlow.easeOut(0));
    assertEquals(1, CandidateGlow.easeOut(1));
    assertEquals(1, CandidateGlow.easeOut(3));
    assertTrue(CandidateGlow.easeOut(0.5) > 0.5, "quick at first");
    assertEquals(0, CandidateGlow.bloom(1_000, 1_000));
    assertEquals(1, CandidateGlow.bloom(1_000, 1_000 + CandidateGlow.BLOOM_NANOS));
  }

  @Test
  void theGlowStaysOnTheCandidatesOwnPointInItsColour() {
    CandidateGlow glow = new CandidateGlow();
    glow.begin("position", false, 0);
    BufferedImage image = canvas();
    paint(glow, image, "K10", CYAN, 1f);

    int centre = centre("K10");
    assertEquals(0, alpha(image, centre, centre), "the middle, under the numbers, stays clear");
    int rim = rimAlpha(image, centre);
    assertTrue(rim > 200, "a bright rim at the disc's edge: " + rim);
    Color rimColour = new Color(image.getRGB(centre + RADIUS, centre), true);
    float[] hsb =
        Color.RGBtoHSB(rimColour.getRed(), rimColour.getGreen(), rimColour.getBlue(), null);
    assertEquals(CYAN, hsb[0], 0.03, "in the disc's own hue");
    int halo = RADIUS + CandidateGlow.halo(RADIUS);
    assertEquals(0, alpha(image, centre + halo + 1, centre), "nothing past the thin halo");
    assertTrue(halo < SQUARE * 0.7, "the halo ends well before the next point's middle");
  }

  @Test
  void theHaloNeverLandsOnANeighbouringStone() {
    CandidateGlow glow = new CandidateGlow();
    Stone[] stones = new Stone[19 * 19];
    Arrays.fill(stones, Stone.EMPTY);
    int[] right = Board.asCoordinates("L10").get();
    stones[Board.getIndex(right[0], right[1])] = Stone.WHITE;
    glow.layout(stones, SQUARE, SQUARE, RADIUS - 1);
    glow.begin("position", false, 0);
    BufferedImage image = canvas();
    paint(glow, image, "K10", CYAN, 1f);

    int centre = centre("K10");
    int justOutside = RADIUS + 2;
    assertEquals(0, alpha(image, centre + justOutside, centre), "no light on the white stone");
    assertTrue(alpha(image, centre - justOutside, centre) > 0, "the halo shows over empty wood");
  }

  @Test
  void aNewPositionBloomsUnlessTheUserStepsQuickly() {
    CandidateGlow glow = new CandidateGlow();
    assertFalse(glow.begin("first", true, 0), "the first position shows at once");
    paint(glow, canvas(), "K10", CYAN, 1f);

    long later = 1_000_000_000L;
    assertTrue(glow.begin("second", true, later), "a new position asks for frames");
    BufferedImage start = canvas();
    paint(glow, start, "K10", CYAN, 1f);
    assertEquals(0, rimAlpha(start, centre("K10")), "the glow starts dark");
    assertTrue(glow.isBlooming());

    long middle = later + CandidateGlow.BLOOM_NANOS / 2;
    assertTrue(glow.begin("second", true, middle), "still blooming, so another frame is due");
    BufferedImage half = canvas();
    paint(glow, half, "K10", CYAN, 1f);
    int halfway = rimAlpha(half, centre("K10"));
    assertTrue(halfway > 0 && halfway < 230, "half grown: " + halfway);

    long done = later + CandidateGlow.BLOOM_NANOS;
    glow.begin("second", true, done);
    BufferedImage grown = canvas();
    paint(glow, grown, "K10", CYAN, 1f);
    assertTrue(rimAlpha(grown, centre("K10")) > 200);
    assertFalse(glow.isBlooming());
    assertFalse(glow.begin("second", true, done + 1), "no frames once grown");

    long quick = done + CandidateGlow.FAST_STEP_NANOS / 2;
    glow.begin("third", true, quick);
    glow.begin("fourth", true, quick + CandidateGlow.FAST_STEP_NANOS / 2);
    BufferedImage stepped = canvas();
    paint(glow, stepped, "K10", CYAN, 1f);
    assertTrue(rimAlpha(stepped, centre("K10")) > 200, "quick steps show the glow at once");
  }

  @Test
  void hiddenGlowsPaintNothingAndComeBackAtFullStrength() {
    CandidateGlow glow = new CandidateGlow();
    glow.begin("first", true, 0);
    glow.reset();
    BufferedImage hidden = canvas();
    paint(glow, hidden, "K10", CYAN, 1f);
    assertEquals(0, rimAlpha(hidden, centre("K10")));

    glow.begin("second", true, 1_000_000_000L);
    BufferedImage shown = canvas();
    paint(glow, shown, "K10", CYAN, 1f);
    assertTrue(rimAlpha(shown, centre("K10")) > 200, "no bloom after being hidden");
  }

  @Test
  void aWeakerMoveGlowsLess() {
    CandidateGlow glow = new CandidateGlow();
    glow.begin("position", false, 0);
    BufferedImage best = canvas();
    paint(glow, best, "K10", CYAN, 1f);
    BufferedImage weak = canvas();
    paint(glow, weak, "K10", CYAN, CandidateGlow.strength(false, 0.1));
    assertTrue(rimAlpha(weak, centre("K10")) < rimAlpha(best, centre("K10")) / 3);
  }

  @Test
  void glowPicturesAreMadeOncePerHueStepAndSize() {
    CandidateGlow glow = new CandidateGlow();
    BufferedImage first = glow.sprite(CYAN, 20);
    assertSame(first, glow.sprite(CYAN + 0.001f, 20), "the same hue step");
    assertNotSame(first, glow.sprite(0.1f, 20), "another colour");
    BufferedImage resized = glow.sprite(CYAN, 24);
    assertNotSame(first, resized);
    assertEquals((24 + CandidateGlow.halo(24)) * 2 + 1, resized.getWidth());
  }

  private static BufferedImage canvas() {
    return new BufferedImage(SQUARE * 20, SQUARE * 20, BufferedImage.TYPE_INT_ARGB);
  }

  private static int centre(String coordinate) {
    return SQUARE + SQUARE * Board.asCoordinates(coordinate).get()[0];
  }

  private static void paint(
      CandidateGlow glow, BufferedImage image, String coordinate, float hue, float strength) {
    int[] point = Board.asCoordinates(coordinate).get();
    Graphics2D g = image.createGraphics();
    try {
      glow.paintDisc(
          g,
          coordinate,
          SQUARE + SQUARE * point[0],
          SQUARE + SQUARE * point[1],
          RADIUS,
          hue,
          strength);
    } finally {
      g.dispose();
    }
  }

  /** The brightest point of the rim, just around the disc's edge to the right of its centre. */
  private static int rimAlpha(BufferedImage image, int centre) {
    int brightest = 0;
    for (int x = centre + RADIUS - 2; x <= centre + RADIUS + 1; x++) {
      brightest = Math.max(brightest, alpha(image, x, centre));
    }
    return brightest;
  }

  private static int alpha(BufferedImage image, int x, int y) {
    return image.getRGB(x, y) >>> 24;
  }
}
