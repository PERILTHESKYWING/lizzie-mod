package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.Board;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CandidateGlowTest {
  private static final int SQUARE = 20;
  private static final int ORIGIN = 30;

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
  void strengthFollowsPolicyOnALogScaleWithAFaintFloor() {
    assertEquals(0f, CandidateGlow.strength(0));
    assertEquals(0f, CandidateGlow.strength(0.1));
    assertEquals(0f, CandidateGlow.strength(Double.NaN));
    assertEquals(CandidateGlow.MIN_STRENGTH, CandidateGlow.strength(0.12), 1e-6);
    assertEquals(0.37, CandidateGlow.strength(1), 0.01);
    assertEquals(0.63, CandidateGlow.strength(5), 0.01);
    assertEquals(1f, CandidateGlow.strength(50), 0.01);
    assertEquals(1f, CandidateGlow.strength(100));
    float previous = 0;
    for (double policy = 0.12; policy <= 100; policy *= 1.5) {
      float strength = CandidateGlow.strength(policy);
      assertTrue(strength >= previous, "never dimmer for a higher policy: " + policy);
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
  void onlyCandidatesWithADiscGlow() {
    assertFalse(CandidateGlow.hasDisc(move("D4", 0, 40, 0), 0), "not searched");
    assertTrue(CandidateGlow.hasDisc(move("D4", 10, 40, 0), 0), "no limit");
    assertTrue(CandidateGlow.hasDisc(move("D4", 10, 40, 2), 3), "inside the limit");
    assertFalse(CandidateGlow.hasDisc(move("D4", 10, 40, 3), 3), "past the limit");
    MoveData unlimited = move("D4", 10, 40, 3);
    unlimited.lastTimeUnlimited = true;
    assertTrue(CandidateGlow.hasDisc(unlimited, 3));
  }

  @Test
  void paintsLightOnlyUnderSearchedCandidates() {
    CandidateGlow glow = new CandidateGlow();
    BufferedImage image = canvas();
    glow.showPosition("position", 0);
    paint(glow, image, List.of(move("D4", 50, 60, 0), move("Q16", 0, 30, 1)), true, 0);

    assertTrue(alphaAt(image, "D4") > 200, "a strong policy glows brightly at once");
    assertEquals(0, alphaAt(image, "Q16"), "an unsearched move has no disc and no light");
    assertFalse(glow.isBlooming(), "the first position shows without an animation");
  }

  @Test
  void aNewPositionBloomsUnlessTheUserStepsQuickly() {
    CandidateGlow glow = new CandidateGlow();
    List<MoveData> moves = List.of(move("D4", 50, 60, 0));
    glow.showPosition("first", 0);
    paint(glow, canvas(), moves, true, 0);

    long later = 1_000_000_000L;
    glow.showPosition("second", later);
    BufferedImage start = canvas();
    paint(glow, start, moves, true, later);
    assertEquals(0, alphaAt(start, "D4"), "the light starts dark");
    assertTrue(glow.isBlooming());

    BufferedImage middle = canvas();
    paint(glow, middle, moves, true, later + CandidateGlow.BLOOM_NANOS / 2);
    int halfway = alphaAt(middle, "D4");
    assertTrue(halfway > 0 && halfway < 230, "half grown: " + halfway);

    BufferedImage done = canvas();
    paint(glow, done, moves, true, later + CandidateGlow.BLOOM_NANOS);
    assertTrue(alphaAt(done, "D4") > 200);
    assertFalse(glow.isBlooming(), "no frames once grown");

    long quick = later + CandidateGlow.FAST_STEP_NANOS / 2;
    glow.showPosition("third", quick);
    BufferedImage stepped = canvas();
    paint(glow, stepped, moves, true, quick);
    assertTrue(alphaAt(stepped, "D4") > 200, "quick steps show the light at once");
    assertFalse(glow.isBlooming());
  }

  @Test
  void withoutAnimationTheLightIsAlwaysFull() {
    CandidateGlow glow = new CandidateGlow();
    List<MoveData> moves = List.of(move("D4", 50, 60, 0));
    glow.showPosition("first", 0);
    glow.showPosition("second", 1_000_000_000L);
    BufferedImage image = canvas();
    paint(glow, image, moves, false, 1_000_000_000L);
    assertTrue(alphaAt(image, "D4") > 200);
    assertFalse(glow.isBlooming());
  }

  @Test
  void resetShowsTheNextPositionAtFullStrength() {
    CandidateGlow glow = new CandidateGlow();
    List<MoveData> moves = List.of(move("D4", 50, 60, 0));
    glow.showPosition("first", 0);
    glow.reset();
    glow.showPosition("second", 1_000_000_000L);
    BufferedImage image = canvas();
    paint(glow, image, moves, true, 1_000_000_000L);
    assertTrue(alphaAt(image, "D4") > 200, "lights that were hidden come back without a bloom");
  }

  @Test
  void theLightPictureIsMadeOncePerSize() {
    CandidateGlow glow = new CandidateGlow();
    BufferedImage first = glow.sprite(10);
    assertSame(first, glow.sprite(10));
    BufferedImage resized = glow.sprite(12);
    assertNotSame(first, resized);
    assertEquals(25, resized.getWidth());
    assertTrue(resized.getRGB(12, 12) >>> 24 >= 250, "solid at the centre");
    assertEquals(0, resized.getRGB(0, 0) >>> 24, "nothing in the corner");
    assertTrue(resized.getRGB(12, 1) >>> 24 < 40, "soft towards the edge");
  }

  private static MoveData move(String coordinate, int playouts, double policy, int order) {
    MoveData move = new MoveData();
    move.coordinate = coordinate;
    move.playouts = playouts;
    move.policy = policy;
    move.order = order;
    return move;
  }

  private static BufferedImage canvas() {
    int size = ORIGIN * 2 + SQUARE * 18;
    return new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
  }

  private static void paint(
      CandidateGlow glow, BufferedImage image, List<MoveData> moves, boolean animate, long now) {
    Graphics2D g = image.createGraphics();
    try {
      glow.paint(g, moves, 0, ORIGIN, ORIGIN, SQUARE, SQUARE, animate, now);
    } finally {
      g.dispose();
    }
  }

  private static int alphaAt(BufferedImage image, String coordinate) {
    int[] point = Board.asCoordinates(coordinate).get();
    return image.getRGB(ORIGIN + SQUARE * point[0], ORIGIN + SQUARE * point[1]) >>> 24;
  }
}
