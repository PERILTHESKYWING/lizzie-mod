package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.gui.ClawdProps.Prop;
import featurecat.lizzie.gui.ClawdScene.Frame;
import featurecat.lizzie.gui.ClawdScene.Kind;
import featurecat.lizzie.gui.ClawdScene.Stage;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClawdSceneTest {
  /** A 760 px board with lines 38 px apart; the target is the 4-4 point at the lower right. */
  private static final Stage STAGE = new Stage(760, 760, 608, 608, 38, true, false);

  private static Frame at(Kind kind, long t) {
    return ClawdScene.frame(kind, STAGE, t, 0);
  }

  private static Rectangle2D board() {
    return new Rectangle2D.Double(0, 0, STAGE.width(), STAGE.height());
  }

  @Test
  void everySceneStartsAndEndsWithClawdOffTheBoard() {
    for (Kind kind : Kind.values()) {
      long total = ClawdScene.duration(kind, 0);
      assertFalse(
          ClawdScene.body(at(kind, 0)).intersects(board()), kind + " starts out of the board");
      assertFalse(
          ClawdScene.body(at(kind, total)).intersects(board()), kind + " ends out of the board");
      Frame resting = ClawdScene.resting(kind, STAGE, 0);
      assertTrue(ClawdScene.body(resting).intersects(board()), kind + " shows up in between");
    }
  }

  @Test
  void theLinesCardComesInAfterClawdAndLeavesWithHim() {
    for (Kind kind : Kind.values()) {
      long in = ClawdScene.cardAt(kind);
      long total = ClawdScene.duration(kind, 0);
      assertEquals(0, at(kind, in - 1).card(), 1e-9, kind + " before its card");
      assertEquals(1, at(kind, in + 200).card(), 1e-9, kind + " card shown");
      assertEquals(0, at(kind, total).card(), 1e-9, kind + " card gone at the end");
      assertTrue(total - in >= 1400, kind + " leaves time to read the line: " + (total - in));
    }
  }

  @Test
  void aLongLineHoldsTheSceneLonger() {
    for (Kind kind : Kind.values()) {
      assertEquals(ClawdScene.duration(kind, 0) + 700, ClawdScene.duration(kind, 700));
      Frame late = ClawdScene.frame(kind, STAGE, ClawdScene.duration(kind, 0) - 10, 700);
      assertEquals(1, late.card(), 1e-9, kind + " still shows its card");
    }
  }

  @Test
  void theSlashIsCutWhileHeLeapsWithTheSwordAndThenFades() {
    Set<Prop> swords = new HashSet<>();
    double drawn = -1;
    double glow = 2;
    boolean leapt = false;
    double ground = at(Kind.SLASH, 450).floor();
    for (long t = 0; t <= ClawdScene.duration(Kind.SLASH, 0); t += 10) {
      Frame f = at(Kind.SLASH, t);
      if (t < 2400) {
        swords.add(f.prop());
      }
      leapt |= f.floor() < ground - STAGE.height() * 0.1;
      if (f.slash() >= 0 && f.slash() < 1) {
        assertTrue(f.slash() >= drawn, "the cut only grows");
        drawn = f.slash();
      } else if (f.slash() == 1) {
        assertTrue(f.afterglow() <= glow, "then it only fades");
        glow = f.afterglow();
      }
    }
    assertTrue(leapt, "he leaps into the cut");
    assertTrue(swords.containsAll(Set.of(Prop.SWORD_UP, Prop.SWORD_FORWARD, Prop.SWORD_DOWN)));
    assertEquals(-1, at(Kind.SLASH, 600).slash(), 1e-9, "no cut before the leap");
    assertEquals(-1, at(Kind.SLASH, 2500).slash(), 1e-9, "the cut is gone by the end");
    Point2D start = ClawdScene.slashPoint(STAGE, 0);
    Point2D end = ClawdScene.slashPoint(STAGE, 1);
    assertTrue(end.distance(start) > STAGE.width() * 0.3, "it sweeps across the board");
    assertEquals(0, ClawdScene.slashThickness(STAGE, 0), 1e-9);
    assertTrue(ClawdScene.slashThickness(STAGE, 0.5) > ClawdScene.slashThickness(STAGE, 0.9));
  }

  @Test
  void hePlaysTheStoneOnItsPointStandingBesideIt() {
    Frame carrying = at(Kind.PLAY_STONE, 500);
    assertEquals(Prop.WHITE_STONE, carrying.prop(), "he carries the stone over his head");
    assertEquals(0, carrying.stoneAlpha(), 1e-9);

    Frame landed = at(Kind.PLAY_STONE, ClawdScene.LAND);
    assertEquals(Prop.NONE, landed.prop());
    assertEquals(STAGE.targetX(), landed.stoneX(), 1e-6);
    assertEquals(STAGE.targetY(), landed.stoneY(), 1e-6);
    assertTrue(landed.stoneRadius() < STAGE.square() * 0.6, "the size of a stone on the board");
    assertEquals(0, landed.ripple(), 1e-9, "rings spread from the landing");

    Frame flying = at(Kind.PLAY_STONE, (1050 + ClawdScene.LAND) / 2);
    assertTrue(flying.stoneY() < STAGE.targetY() - STAGE.square(), "the stone arcs up first");
    Rectangle2D body = ClawdScene.body(landed);
    assertFalse(body.contains(STAGE.targetX(), STAGE.targetY()), "he does not hide the point");
    assertTrue(body.getMaxX() < STAGE.targetX(), "from the left for a point on the right");
    Frame resting = at(Kind.PLAY_STONE, 2200);
    assertEquals(1, resting.stoneAlpha(), 1e-9, "the stone stays on its point");
    assertEquals(STAGE.targetX(), resting.stoneX(), 1e-6);
    assertEquals(STAGE.targetY(), resting.stoneY(), 1e-6);
    long total = ClawdScene.duration(Kind.PLAY_STONE, 0);
    assertEquals(0, at(Kind.PLAY_STONE, total).stoneAlpha(), 1e-9, "and goes with the scene");

    Stage left = new Stage(760, 760, 114, 152, 38, false, true);
    Frame fromRight = ClawdScene.frame(Kind.PLAY_STONE, left, ClawdScene.LAND, 0);
    assertTrue(ClawdScene.body(fromRight).getMinX() > left.targetX(), "and from the right");
    assertEquals(Prop.BLACK_STONE, ClawdScene.frame(Kind.PLAY_STONE, left, 500, 0).prop());
  }

  @Test
  void heKnocksOnTheScreenThreeTimesFromUpClose() {
    int knocks = 0;
    double last = -1;
    for (long t = 0; t <= ClawdScene.duration(Kind.KNOCK, 0); t += 5) {
      double knock = at(Kind.KNOCK, t).knock();
      if (knock >= 0 && (last < 0 || knock < last)) {
        knocks++;
      }
      last = knock;
    }
    assertEquals(ClawdScene.KNOCKS.length, knocks);
    Frame close = at(Kind.KNOCK, ClawdScene.KNOCKS[0]);
    Frame far = at(Kind.PEEK_UP, 1000);
    assertTrue(close.cell() > far.cell() * 2, "much bigger than in the other scenes");
    assertTrue(STAGE.width() - close.width() < STAGE.width() * 0.6, "most of the board wide");
    assertNotEquals(close.pose(), at(Kind.KNOCK, ClawdScene.KNOCKS[0] - 100).pose());
  }

  @Test
  void hePeeksInFromTheBottomOrTheSideWithoutLeavingTheEdge() {
    Frame up = ClawdScene.resting(Kind.PEEK_UP, STAGE, 0);
    assertTrue(up.floor() > STAGE.height(), "his feet stay below the board's edge");
    assertTrue(up.floor() - up.height() < STAGE.height(), "his head is in");
    Frame side = ClawdScene.resting(Kind.PEEK_SIDE, STAGE, 0);
    assertTrue(side.x() + side.width() > STAGE.width(), "half of him stays past the right edge");
    assertTrue(side.x() < STAGE.width(), "the rest leans in");
  }

  @Test
  void theSwordIsHeldInTheArmThatHoldsIt() {
    assertEquals(ClawdSprite.Arm.HIGH, ClawdProps.arm(Prop.SWORD_UP));
    assertEquals(ClawdSprite.Arm.POINT, ClawdProps.arm(Prop.SWORD_FORWARD));
    assertEquals(ClawdSprite.Arm.UP, ClawdProps.arm(Prop.BLACK_STONE));
    for (Prop sword : new Prop[] {Prop.SWORD_UP, Prop.SWORD_FORWARD, Prop.SWORD_DOWN}) {
      int[][] cells = ClawdProps.cells(sword);
      assertTrue(cells.length > 2, sword + " has a blade, a guard and a grip");
      boolean touches = false;
      for (int[] arm : ClawdProps.arm(sword).cells) {
        // The right arm mirrors the left one's cells.
        int armLeft = ClawdSprite.COLUMNS - arm[0] - arm[2];
        for (int[] block : cells) {
          boolean x = block[0] <= armLeft + arm[2] && block[0] + block[2] >= armLeft;
          boolean y = block[1] <= arm[1] + arm[3] && block[1] + block[3] >= arm[1];
          touches |= x && y;
        }
      }
      assertTrue(touches, sword + " sits in the hand");
    }
    assertEquals(0, ClawdProps.cells(Prop.NONE).length);
  }
}
