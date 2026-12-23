package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.gui.ClawdProps.Prop;
import featurecat.lizzie.gui.ClawdScene.Frame;
import featurecat.lizzie.gui.ClawdScene.Kind;
import featurecat.lizzie.gui.ClawdScene.Stage;
import java.awt.geom.Rectangle2D;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClawdStoneScenesTest {
  private static final double SQUARE = 38;

  /** A 760 px board with lines 38 px apart, 38 px in from its edges, aimed at point x, y. */
  private static Stage at(int x, int y) {
    return new Stage(760, 760, 38 + x * SQUARE, 38 + y * SQUARE, SQUARE, false, true);
  }

  private static Rectangle2D board(Stage s) {
    return new Rectangle2D.Double(0, 0, s.width(), s.height());
  }

  @Test
  void everyWayOfPlayingAStoneIsAStoneScene() {
    for (Kind kind : ClawdStoneScenes.ALL) {
      assertTrue(kind.placesStone(), kind + " plays a stone");
    }
    assertFalse(Kind.SLASH.placesStone());
    assertFalse(Kind.KNOCK.placesStone());
  }

  @Test
  void whereverItFitsTheStoneLandsExactlyOnItsPointAndStaysThere() {
    int checked = 0;
    for (int x = 0; x < 19; x += 2) {
      for (int y = 0; y < 19; y += 2) {
        Stage s = at(x, y);
        for (Kind kind : ClawdStoneScenes.ALL) {
          if (!ClawdStoneScenes.fits(kind, s)) {
            continue;
          }
          checked++;
          String where = kind + " at " + x + "," + y;
          Frame landed = ClawdScene.frame(kind, s, ClawdScene.LAND, 0);
          assertEquals(s.targetX(), landed.stoneX(), 1e-6, where);
          assertEquals(s.targetY(), landed.stoneY(), 1e-6, where);
          assertEquals(1, landed.stoneAlpha(), 1e-9, where + " shows the stone");
          assertEquals(ClawdStoneScenes.landed(s), landed.stoneRadius(), 1e-6, where);
          assertEquals(0, landed.ripple(), 1e-9, where + " rings spread from the landing");
          Frame later = ClawdScene.frame(kind, s, 2200, 0);
          assertEquals(s.targetX(), later.stoneX(), 1e-6, where + " stays on its point");
          assertEquals(s.targetY(), later.stoneY(), 1e-6, where + " stays on its point");
          assertEquals(1, later.stoneAlpha(), 1e-9, where);
          long total = ClawdScene.duration(kind, 0);
          assertEquals(0, ClawdScene.frame(kind, s, total, 0).stoneAlpha(), 1e-9, where);
          Frame before = ClawdScene.frame(kind, s, ClawdScene.LAND - 120, 0);
          assertTrue(
              before.stoneAlpha() == 0
                  || Math.hypot(before.stoneX() - s.targetX(), before.stoneY() - s.targetY()) > 1,
              where + " is not there before it lands");
        }
      }
    }
    assertTrue(checked > 300, "most points fit most scenes: " + checked);
  }

  @Test
  void clawdAndWhatHeBringsComeInFromOffTheBoardAndLeave() {
    for (int[] point : new int[][] {{3, 3}, {15, 15}, {5, 12}, {14, 8}}) {
      Stage s = at(point[0], point[1]);
      for (Kind kind : ClawdStoneScenes.ALL) {
        if (!ClawdStoneScenes.fits(kind, s)) {
          continue;
        }
        String where = kind + " at " + point[0] + "," + point[1];
        long total = ClawdScene.duration(kind, 0);
        for (long t : new long[] {0, total}) {
          Frame f = ClawdScene.frame(kind, s, t, 0);
          assertFalse(ClawdScene.body(f).intersects(board(s)), where + " at " + t);
          Rectangle2D rig = ClawdStoneScenes.rigBounds(f);
          assertTrue(rig == null || !rig.intersects(board(s)), where + " rig at " + t);
        }
        Frame resting = ClawdScene.resting(kind, s, 0);
        assertTrue(ClawdScene.body(resting).intersects(board(s)), where + " shows up");
      }
    }
  }

  @Test
  void heSetsItDownByHandFromAcrossTheBoard() {
    Stage s = at(5, 12);
    assertTrue(ClawdStoneScenes.fits(Kind.PLACE_BY_HAND, s));
    Frame reaching = ClawdScene.frame(Kind.PLACE_BY_HAND, s, 900, 0);
    Rectangle2D body = ClawdScene.body(reaching);
    assertTrue(body.getMaxY() < s.targetY() - SQUARE, "he leans in above the point");
    assertTrue(reaching.rig().reaching(), "his arm reaches down");
    assertEquals(reaching.floor() - 3 * reaching.cell(), reaching.rig().reachTop(), 1e-6);
    assertTrue(reaching.rig().reachBottom() > s.targetY() - SQUARE, "down to the point");
    assertEquals(1, reaching.stoneAlpha(), 1e-9, "the stone in his hand");
    assertTrue(reaching.stoneY() < s.targetY(), "held over the point");
    assertTrue(reaching.stoneRadius() > ClawdStoneScenes.landed(s), "lifted, so a bit bigger");
    assertFalse(
        ClawdScene.frame(Kind.PLACE_BY_HAND, s, 2200, 0).rig().reaching(), "then pulls back");
    assertFalse(ClawdStoneScenes.fits(Kind.PLACE_BY_HAND, at(9, 1)), "no room above the top row");
    assertFalse(
        ClawdStoneScenes.fits(Kind.PLACE_BY_HAND, at(9, 18)), "too far to reach across the board");
  }

  @Test
  void theCatapultStandsInTheFarCornerAndFiresOnce() {
    Stage right = at(15, 4);
    Frame aiming = ClawdScene.frame(Kind.CATAPULT, right, 600, 0);
    assertTrue(aiming.rig().catapult());
    assertFalse(aiming.rig().catapultLeft(), "a point on the right: it throws to the right");
    assertTrue(aiming.rig().catapultX() < right.width() / 2, "from the left");
    assertEquals(ClawdStoneScenes.REST_ANGLE, aiming.rig().catapultAngle(), 1e-9);
    Frame loaded = ClawdScene.frame(Kind.CATAPULT, right, 800, 0);
    assertEquals(Prop.NONE, loaded.prop());
    assertTrue(
        loaded.stoneY() > right.height() - 12 * loaded.cell(), "the stone waits in the cup below");
    Frame fired = ClawdScene.frame(Kind.CATAPULT, right, 1100, 0);
    assertEquals(ClawdStoneScenes.THROWN_ANGLE, fired.rig().catapultAngle(), 1e-9);
    Stage low = at(15, 12);
    Frame flying = ClawdScene.frame(Kind.CATAPULT, low, 1140, 0);
    assertTrue(flying.stoneY() < low.targetY() - 2 * SQUARE, "the stone flies high");
    assertEquals(
        ClawdStoneScenes.REST_ANGLE,
        ClawdScene.frame(Kind.CATAPULT, right, 2200, 0).rig().catapultAngle(),
        1e-9,
        "the arm falls back");

    Stage left = at(3, 8);
    assertTrue(ClawdScene.frame(Kind.CATAPULT, left, 600, 0).rig().catapultLeft());
    Stage nineByNine = new Stage(760, 760, 76 + 4 * 76, 76 + 8 * 76, 76, false, true);
    assertFalse(
        ClawdStoneScenes.fits(Kind.CATAPULT, nineByNine),
        "a point a few lines from the catapult is no shot at all");
  }

  @Test
  void heDropsItFromACloudRightAboveThePoint() {
    Stage s = at(12, 10);
    Frame holding = ClawdScene.frame(Kind.CLOUD_DROP, s, 900, 0);
    assertTrue(holding.rig().cloud());
    assertEquals(s.targetX(), holding.stoneX(), 1e-6, "right above the point");
    assertTrue(holding.stoneY() < s.targetY() - 2 * SQUARE, "well above it");
    assertTrue(holding.rig().cloudY() < holding.floor(), "his feet sink into the cloud");
    Frame falling = ClawdScene.frame(Kind.CLOUD_DROP, s, 1250, 0);
    assertEquals(s.targetX(), falling.stoneX(), 1e-6, "it falls straight down");
    assertTrue(falling.stoneY() > holding.stoneY() && falling.stoneY() < s.targetY());
    assertFalse(ClawdStoneScenes.fits(Kind.CLOUD_DROP, at(9, 1)), "no sky above the top row");
  }

  @Test
  void heLeapsOverThePointSlamsTheStoneDownAndLandsBesideIt() {
    Stage s = at(5, 12);
    assertTrue(ClawdStoneScenes.fits(Kind.DUNK, s));
    Frame running = ClawdScene.frame(Kind.DUNK, s, 400, 0);
    assertEquals(Prop.BLACK_STONE, running.prop(), "he carries it over his head");
    Frame apex = ClawdScene.frame(Kind.DUNK, s, ClawdStoneScenes.APEX, 0);
    assertEquals(s.targetX(), apex.x() + apex.width() / 2, 1e-6, "right over the point at the top");
    assertTrue(apex.floor() < running.floor() - 2 * SQUARE, "a real leap");
    Frame slam = ClawdScene.frame(Kind.DUNK, s, ClawdScene.LAND - 50, 0);
    assertEquals(Prop.NONE, slam.prop());
    assertEquals(s.targetX(), slam.stoneX(), 1e-6, "straight down onto it");
    assertTrue(ClawdScene.frame(Kind.DUNK, s, ClawdScene.LAND, 0).knock() >= 0, "with a thud");
    Frame landed = ClawdScene.frame(Kind.DUNK, s, 2000, 0);
    assertFalse(
        ClawdScene.body(landed).contains(s.targetX(), s.targetY()), "he lands beside the point");
    assertFalse(ClawdStoneScenes.fits(Kind.DUNK, at(9, 1)), "no room to leap above the top");
  }

  @Test
  void thePickFitsThePointAndNeverRepeatsTheLastOne() {
    Random random = new Random(7);
    Stage open = at(5, 12);
    Set<Kind> seen = EnumSet.noneOf(Kind.class);
    Kind last = null;
    for (int i = 0; i < 200; i++) {
      Kind kind = ClawdStoneScenes.pick(open, random, last);
      assertTrue(ClawdStoneScenes.fits(kind, open));
      assertNotEquals(last, kind, "never the same way twice in a row");
      seen.add(kind);
      last = kind;
    }
    assertEquals(EnumSet.copyOf(ClawdStoneScenes.ALL), seen, "every way comes up");

    Stage top = at(9, 1);
    for (int i = 0; i < 50; i++) {
      Kind kind = ClawdStoneScenes.pick(top, random, Kind.CATAPULT);
      assertTrue(ClawdStoneScenes.fits(kind, top), kind + " at the top");
    }
  }

  @Test
  void theRigIsOnlyThereInItsOwnScenes() {
    Stage s = at(5, 12);
    assertNull(ClawdStoneScenes.rigBounds(ClawdScene.frame(Kind.PLAY_STONE, s, 900, 0)));
    assertNull(ClawdStoneScenes.rigBounds(ClawdScene.frame(Kind.DUNK, s, 900, 0)));
    for (Kind kind : EnumSet.of(Kind.PLACE_BY_HAND, Kind.CATAPULT, Kind.CLOUD_DROP)) {
      Rectangle2D rig = ClawdStoneScenes.rigBounds(ClawdScene.frame(kind, s, 900, 0));
      assertNotNull(rig, kind.toString());
      assertTrue(rig.intersects(board(s)), kind + " on the board");
    }
  }
}
