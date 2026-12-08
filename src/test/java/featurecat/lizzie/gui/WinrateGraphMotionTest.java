package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class WinrateGraphMotionTest {
  private static final long GLIDE = WinrateGraphMotion.GLIDE_NANOS;
  private static final long REVEAL = WinrateGraphMotion.REVEAL_NANOS;

  @Test
  void theMarkerGlidesToANewMove() {
    WinrateGraphMotion motion = new WinrateGraphMotion(null);
    Object first = new Object();
    Object second = new Object();
    assertEquals(new Point(10, 50), motion.markerAt(first, 10, 50, 0));

    assertEquals(new Point(10, 50), motion.markerAt(second, 110, 20, 1_000), "starts in place");
    assertTrue(motion.isAnimating());
    Point middle = motion.markerAt(second, 110, 20, 1_000 + GLIDE / 2);
    assertTrue(middle.x > 60 && middle.x < 110, "past halfway (ease-out): " + middle);
    assertTrue(middle.y < 35 && middle.y > 20, "moves up with it: " + middle);
    assertEquals(new Point(110, 20), motion.markerAt(second, 110, 20, 1_000 + GLIDE));
    assertFalse(motion.isAnimating(), "no more frames once there");
  }

  @Test
  void aValueUpdateOnTheSameMoveShowsAtOnce() {
    WinrateGraphMotion motion = new WinrateGraphMotion(null);
    Object node = new Object();
    motion.markerAt(node, 10, 50, 0);
    assertEquals(new Point(10, 44), motion.markerAt(node, 10, 44, 1_000));
    assertFalse(motion.isAnimating(), "analysis updates do not lag behind the curve");
  }

  @Test
  void aGlideRetargetsWhenTheCurveMovesUnderIt() {
    WinrateGraphMotion motion = new WinrateGraphMotion(null);
    Object first = new Object();
    Object second = new Object();
    motion.markerAt(first, 0, 0, 0);
    motion.markerAt(second, 100, 0, 0);
    assertEquals(new Point(100, 40), motion.markerAt(second, 100, 40, GLIDE));
  }

  @Test
  void switchedOffTheMarkerJumps() {
    WinrateGraphMotion motion = new WinrateGraphMotion(null);
    motion.setEnabled(false);
    motion.markerAt(new Object(), 10, 50, 0);
    assertEquals(new Point(110, 20), motion.markerAt(new Object(), 110, 20, 1_000));
    assertFalse(motion.isAnimating());
  }

  @Test
  void aForgottenMarkerAppearsInPlace() {
    WinrateGraphMotion motion = new WinrateGraphMotion(null);
    motion.markerAt(new Object(), 10, 50, 0);
    motion.forgetMarker();
    assertEquals(new Point(110, 20), motion.markerAt(new Object(), 110, 20, 1_000));
  }

  @Test
  void glideMovesBothMarkersTogether() {
    WinrateGraphMotion motion = new WinrateGraphMotion(null);
    Graphics2D g = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB).createGraphics();
    int[] plot = {0, 0, 200, 100};
    Object first = new Object();
    Object second = new Object();
    motion.glide(first, new int[] {10, 50}, new int[] {10, 70}, plot, 0, g);

    int[][] start = motion.glide(second, new int[] {110, 20}, new int[] {110, 60}, plot, 5, g);
    assertArrayEquals(new int[] {10, 50}, start[0]);
    assertArrayEquals(new int[] {10, 90}, start[1], "the score marker keeps its offset");

    int[][] end = motion.glide(second, new int[] {110, 20}, null, plot, 5 + GLIDE, g);
    assertArrayEquals(new int[] {110, 20}, end[0]);
    assertNull(end[1]);

    int[][] none = motion.glide(second, null, null, plot, 5 + GLIDE, g);
    assertNull(none[0]);
    assertNull(none[1]);
    g.dispose();
  }

  @Test
  void thePlayheadShowsOnlyWhileTheMarkerGlides() {
    WinrateGraphMotion motion = new WinrateGraphMotion(null);
    int[] plot = {0, 0, 200, 100};
    Object first = new Object();
    Object second = new Object();

    BufferedImage still = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = still.createGraphics();
    motion.glide(first, new int[] {10, 80}, null, plot, 0, g);
    g.dispose();
    assertEquals(0, still.getRGB(10, 50) >>> 24, "a still graph has no guide line");

    BufferedImage moving = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB);
    g = moving.createGraphics();
    motion.glide(second, new int[] {110, 80}, null, plot, 1_000, g);
    g.dispose();
    assertTrue(moving.getRGB(10, 50) >>> 24 > 0, "the playhead leaves with the marker");

    BufferedImage arrived = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB);
    g = arrived.createGraphics();
    motion.glide(second, new int[] {110, 80}, null, plot, 1_000 + GLIDE, g);
    g.dispose();
    assertEquals(0, arrived.getRGB(110, 50) >>> 24, "and fades out once it arrives");
  }

  @Test
  void aNewGameDrawsInOnceItHasACurve() {
    WinrateGraphMotion motion = new WinrateGraphMotion(null);
    Object game = new Object();
    motion.showGame(game, () -> false, 0);
    assertEquals(1, motion.revealFraction(0), "nothing to sweep yet");
    assertFalse(motion.isAnimating());

    motion.showGame(game, () -> true, 1_000);
    assertEquals(0, motion.revealFraction(1_000));
    assertTrue(motion.isAnimating());
    double middle = motion.revealFraction(1_000 + REVEAL / 2);
    assertTrue(middle > 0.3 && middle < 0.7, "about halfway: " + middle);
    assertEquals(1, motion.revealFraction(1_000 + REVEAL));
    assertFalse(motion.isAnimating());

    motion.showGame(game, () -> true, 5 * REVEAL);
    assertEquals(1, motion.revealFraction(5 * REVEAL), "the same game does not draw in again");
  }

  @Test
  void switchedOffANewGameShowsAtOnce() {
    WinrateGraphMotion motion = new WinrateGraphMotion(null);
    motion.setEnabled(false);
    motion.showGame(new Object(), () -> true, 0);
    assertEquals(1, motion.revealFraction(0));
    assertFalse(motion.isAnimating());
  }

  @Test
  void clipToRevealLimitsLaterDrawingToTheSweptPart() {
    BufferedImage image = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    Graphics2D other = image.createGraphics();
    int[] pane = {5, 0, 150, 80};
    WinrateGraphMotion.clipToReveal(0.5, 10, 100, pane, g, null, other);
    assertEquals(new Rectangle(5, 0, 55, 80), g.getClipBounds());
    assertEquals(new Rectangle(5, 0, 55, 80), other.getClipBounds());

    Graphics2D finished = image.createGraphics();
    WinrateGraphMotion.clipToReveal(1, 10, 100, pane, finished);
    assertNull(finished.getClip(), "a finished sweep clips nothing");
    g.dispose();
    other.dispose();
    finished.dispose();
  }

  @Test
  void aCurveNeedsTwoAnalysedPositionsOnTheMainLine() {
    BoardHistoryNode root = node(false);
    BoardHistoryNode second = root.add(node(true));
    BoardHistoryNode third = second.add(node(false));
    assertFalse(WinrateGraphMotion.hasCurve(third), "one analysed position is a dot, not a curve");
    assertFalse(WinrateGraphMotion.hasCurve(null));

    BoardHistoryNode fourth = third.add(node(true));
    assertTrue(WinrateGraphMotion.hasCurve(root));
    assertTrue(WinrateGraphMotion.hasCurve(fourth), "found from any node of the game");
  }

  private static BoardHistoryNode node(boolean analysed) {
    BoardData data = BoardData.empty(19, 19);
    if (analysed) data.setPlayouts(100);
    return new BoardHistoryNode(data);
  }
}
