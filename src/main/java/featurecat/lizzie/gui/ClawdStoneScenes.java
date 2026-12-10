package featurecat.lizzie.gui;

import featurecat.lizzie.gui.ClawdProps.Prop;
import featurecat.lizzie.gui.ClawdScene.Frame;
import featurecat.lizzie.gui.ClawdScene.Kind;
import featurecat.lizzie.gui.ClawdScene.Rig;
import featurecat.lizzie.gui.ClawdScene.Stage;
import featurecat.lizzie.gui.ClawdSprite.Arm;
import featurecat.lizzie.gui.ClawdSprite.Eyes;
import featurecat.lizzie.gui.ClawdSprite.Pose;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The ways Clawd plays a stone, so the same scene does not come back every time: he carries it over
 * and tosses it ({@link Kind#PLAY_STONE}), leans in from across the board and sets it down by hand
 * like a player, launches it with a little catapult, drops it from a cloud, or leaps over the point
 * and slams it down. Each lands the stone exactly on its point at {@link ClawdScene#LAND}, and each
 * is only picked where it makes sense for that point ({@link #fits}): no leaning in to a point
 * right at the top edge, no catapult shot of a few lines, no cloud above the top of the board.
 */
final class ClawdStoneScenes {
  static final List<Kind> ALL =
      List.of(Kind.PLAY_STONE, Kind.PLACE_BY_HAND, Kind.CATAPULT, Kind.CLOUD_DROP, Kind.DUNK);

  /**
   * The catapult, in cells of Clawd's art, as it throws to the right: its frame's width, and the
   * pivot of its arm from the frame's left and up from the floor.
   */
  static final double CATAPULT_WIDTH = 12;

  static final double PIVOT_X = 8.5;
  static final double PIVOT_Y = 8.5;

  /** From the pivot to the cup. */
  static final double CATAPULT_ARM = 7;

  /**
   * The arm's angle in degrees, screen y down, as it throws to the right: lying back on the frame
   * with its cup on the base, and flung up and over at the end of the throw.
   */
  static final double REST_ANGLE = 155;

  static final double THROWN_ANGLE = 285;

  /** When the catapult fires, and when the stone leaves its cup. */
  static final long FIRE = 900;

  static final long RELEASE = 930;

  /** The cloud, in cells. */
  static final int CLOUD_WIDTH = 16;

  static final int CLOUD_HEIGHT = 6;

  private ClawdStoneScenes() {}

  /**
   * One of the scenes that fit the point, at random, other than {@code last}; the carried toss
   * always fits, so there is always one.
   */
  static Kind pick(Stage stage, Random random, Kind last) {
    List<Kind> fitting = new ArrayList<>();
    for (Kind kind : ALL) {
      if (kind != last && fits(kind, stage)) {
        fitting.add(kind);
      }
    }
    if (fitting.isEmpty()) {
      return Kind.PLAY_STONE;
    }
    return fitting.get(random.nextInt(fitting.size()));
  }

  /** Whether {@code kind} makes sense for the stage's point. */
  static boolean fits(Kind kind, Stage s) {
    switch (kind) {
      case PLAY_STONE:
        return true;
      case PLACE_BY_HAND:
        {
          // He leans in over the board above the point, with most of him in view, and reaches no
          // farther than a player across the board would.
          double c = ClawdScene.cell(kind, s.width());
          double floor = byHandFloor(s, c);
          return floor >= 6 * c && s.targetY() - floor <= s.square() * 4.5;
        }
      case CATAPULT:
        {
          double c = ClawdScene.cell(kind, s.width());
          Point2D from = launch(s, c);
          return Math.hypot(s.targetX() - from.getX(), s.targetY() - from.getY()) >= s.square() * 5
              && !catapultFootprint(s, c)
                  .intersects(
                      s.targetX() - s.square(),
                      s.targetY() - s.square(),
                      s.square() * 2,
                      s.square() * 2);
        }
      case CLOUD_DROP:
        {
          // Room above the point for the drop, with his head on the board.
          double c = ClawdScene.cell(kind, s.width());
          return cloudFloor(s, c) - ClawdSprite.ROWS * c >= -c;
        }
      case DUNK:
        {
          // Room above the point for the leap, a run-up on one side and room to land on the other.
          double c = ClawdScene.cell(kind, s.width());
          Dunk d = new Dunk(s, c);
          return d.apexFloor - DUNK_ABOVE_FLOOR * c >= -c
              && d.runFloor <= s.height() + c
              && Math.abs(d.takeoff - s.targetX()) >= s.square()
              && d.landing - 6 * c >= -c
              && d.landing + 6 * c <= s.width() + c;
        }
      default:
        return false;
    }
  }

  // ---- by hand ----

  /** His feet while he reaches: two lines above the point, but never past the board's middle. */
  private static double byHandFloor(Stage s, double c) {
    return Math.min(s.targetY() - s.square() * 2.0, s.height() / 2);
  }

  /**
   * Like a player across the board: holding the stone, he leans in over its far side, reaches down
   * with it, holds it over the point a moment, sets it down and leans back out.
   */
  static Frame byHand(Stage s, long t, long total, double card) {
    double c = ClawdScene.cell(Kind.PLACE_BY_HAND, s.width());
    // He reaches with the arm on the side that keeps him on the board.
    boolean rightArm = s.targetX() - 13 * c >= 0;
    double x = rightArm ? s.targetX() - 15 * c : s.targetX() - c;
    double rest = byHandFloor(s, c);
    double away = -c;
    long exit = total - 500;
    double floor;
    if (t < 450) {
      floor = ClawdScene.lerp(away, rest, ClawdScene.easeOut(t / 450.0));
    } else if (t < exit) {
      floor = rest;
    } else {
      floor = ClawdScene.lerp(rest, away, ClawdScene.easeIn((t - exit) / 500.0));
    }
    double armTop = floor - 3 * c;
    double landed = landed(s);
    double lifted = landed * 1.15;
    double hover = s.targetY() - s.square() * 0.3;
    double stoneX = s.targetX();
    double stoneY;
    double radius = lifted;
    double hand;
    double ripple = -1;
    Pose pose = Pose.REST.tucked();
    if (t < 450) {
      // Comes in with the stone in his hand.
      stoneY = armTop + radius * 0.4;
      hand = armTop;
      pose = pose.eyes(Eyes.DOWN);
    } else if (t < 750) {
      double u = ClawdScene.easeInOut((t - 450) / 300.0);
      stoneY = ClawdScene.lerp(armTop + radius * 0.4, hover, u);
      hand = stoneY - radius * 0.4;
      pose = pose.eyes(Eyes.DOWN);
    } else if (t < 1050) {
      // Holds it over the point a moment: a small sway, a little lift before it goes down.
      double u = (t - 750) / 300.0;
      stoneX = s.targetX() + Math.sin(u * Math.PI * 2) * s.square() * 0.05;
      stoneY = hover - Math.sin(u * Math.PI / 2) * s.square() * 0.1;
      hand = stoneY - radius * 0.4;
      pose = pose.eyes(Eyes.DOWN);
    } else if (t < ClawdScene.LAND) {
      double u = ClawdScene.easeIn((t - 1050) / (double) (ClawdScene.LAND - 1050));
      stoneY = ClawdScene.lerp(hover - s.square() * 0.1, s.targetY(), u);
      radius = ClawdScene.lerp(lifted, landed, u);
      hand = stoneY - radius * 0.4;
      pose = pose.eyes(Eyes.DOWN);
    } else {
      stoneY = s.targetY();
      radius = landed;
      ripple = t < ClawdScene.LAND + 450 ? (t - ClawdScene.LAND) / 450.0 : -1;
      long back = ClawdScene.LAND + 100;
      hand =
          t < back
              ? s.targetY() - landed * 0.4
              : ClawdScene.lerp(
                  s.targetY() - landed * 0.4, armTop, ClawdScene.easeInOut((t - back) / 300.0));
      pose = pose.eyes(t < 2100 ? Eyes.HAPPY : Eyes.OPEN);
    }
    boolean reaching = hand > armTop + 0.5 * c;
    Arm reach = reaching ? Arm.DOWN : Arm.SIDE;
    pose = pose.arms(rightArm ? Arm.SIDE : reach, rightArm ? reach : Arm.SIDE);
    double alpha = t < exit ? 1 : Math.max(0, 1 - (t - exit) / 300.0);
    Rig rig =
        reaching
            ? new Rig(
                stoneX - c,
                armTop,
                hand,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                false,
                Double.NaN,
                Double.NaN)
            : Rig.NONE;
    return new Frame(
        true, x, floor, c, pose, Prop.NONE, -1, 0, stoneX, stoneY, radius, alpha, ripple, -1, 0, 0,
        card, rig);
  }

  // ---- catapult ----

  /** Whether the catapult throws to the right: it stands in the bottom corner farther away. */
  private static boolean throwsRight(Stage s) {
    return s.targetX() >= s.width() / 2;
  }

  private static double catapultFloor(Stage s) {
    return s.height() - 2;
  }

  /** Clawd's grid at rest, behind the catapult. */
  private static double catapultClawd(Stage s, double c) {
    return throwsRight(s) ? s.width() * 0.02 : s.width() * 0.98 - ClawdSprite.COLUMNS * c;
  }

  /** The catapult's frame at rest, his hand on its back. */
  private static double catapultFrame(Stage s, double c) {
    double clawd = catapultClawd(s, c);
    return throwsRight(s) ? clawd + 15 * c : clawd + c - CATAPULT_WIDTH * c;
  }

  /** Clawd and the catapult at rest, with the arm's whole swing. */
  static Rectangle2D catapultFootprint(Stage s, double c) {
    double floor = catapultFloor(s);
    double clawd = catapultClawd(s, c);
    double frame = catapultFrame(s, c);
    double left = Math.min(clawd, frame);
    double right = Math.max(clawd + ClawdSprite.COLUMNS * c, frame + CATAPULT_WIDTH * c);
    double top = floor - (PIVOT_Y + CATAPULT_ARM + 1.5) * c;
    return new Rectangle2D.Double(left, top, right - left, floor - top);
  }

  /** The arm's angle at {@code t}, as it throws to the right. */
  static double armAngle(long t) {
    if (t < 700) {
      return REST_ANGLE;
    }
    if (t < FIRE) {
      // Strains against the catch.
      return REST_ANGLE - 1.5 * Math.abs(Math.sin((t - 700) / 18.0));
    }
    if (t < FIRE + 80) {
      return ClawdScene.lerp(REST_ANGLE, THROWN_ANGLE, ClawdScene.easeOut((t - FIRE) / 80.0));
    }
    if (t < 1300) {
      return THROWN_ANGLE;
    }
    if (t < 1650) {
      // Falls back onto the frame and bounces once.
      return ClawdScene.lerp(THROWN_ANGLE, REST_ANGLE, ClawdScene.easeIn((t - 1300) / 350.0));
    }
    if (t < 1800) {
      return REST_ANGLE + 8 * Math.sin(Math.PI * (t - 1650) / 150.0);
    }
    return REST_ANGLE;
  }

  /** The end of the arm, in board pixels. */
  static Point2D cup(double frameX, double floor, double c, double angle, boolean left) {
    double pivotX = frameX + (left ? CATAPULT_WIDTH - PIVOT_X : PIVOT_X) * c;
    double pivotY = floor - PIVOT_Y * c;
    double a = Math.toRadians(left ? 180 - angle : angle);
    return new Point2D.Double(
        pivotX + Math.cos(a) * CATAPULT_ARM * c, pivotY + Math.sin(a) * CATAPULT_ARM * c);
  }

  /** Where a stone sits in the cup: on the cup's open side. */
  static Point2D inCup(
      double frameX, double floor, double c, double angle, boolean left, double radius) {
    Point2D end = cup(frameX, floor, c, angle, left);
    double a = Math.toRadians(angle);
    double nx = -Math.sin(a) * (left ? -1 : 1);
    double ny = Math.cos(a);
    double out = radius * 0.7 + 0.3 * c;
    return new Point2D.Double(end.getX() + nx * out, end.getY() + ny * out);
  }

  private static double cupStone(double c) {
    return 1.3 * c;
  }

  private static Point2D launch(Stage s, double c) {
    return inCup(
        catapultFrame(s, c), catapultFloor(s), c, armAngle(RELEASE), !throwsRight(s), cupStone(c));
  }

  /**
   * He wheels in a little catapult with the stone in its cup, aims at the point, leans on the back
   * until it fires, watches the stone fly high across the board onto its point, cheers and wheels
   * the catapult back out.
   */
  static Frame catapult(Stage s, long t, long total, double card) {
    double c = ClawdScene.cell(Kind.CATAPULT, s.width());
    boolean right = throwsRight(s);
    boolean left = !right;
    double floor = catapultFloor(s);
    double clawdRest = catapultClawd(s, c);
    double frameRest = catapultFrame(s, c);
    double offstage =
        right ? -(frameRest + CATAPULT_WIDTH * c) - 2 * c : s.width() + 2 * c - frameRest;
    long exit = total - 600;
    double shift;
    if (t < 550) {
      shift = (1 - ClawdScene.easeOut(t / 550.0)) * offstage;
    } else if (t < exit) {
      shift = 0;
    } else {
      shift = ClawdScene.easeIn((t - exit) / 600.0) * offstage;
    }
    boolean rolling = t < 550 || t >= exit;
    double lift = rolling ? Math.abs(Math.sin(t / 70.0)) * c * 0.6 : 0;
    double frameX = frameRest + shift;
    double angle = armAngle(t);
    double landed = landed(s);
    double held = cupStone(c);
    double stoneX;
    double stoneY;
    double radius = held;
    double alpha = 1;
    double ripple = -1;
    Eyes facing = right ? Eyes.RIGHT : Eyes.LEFT;
    Pose pose = Pose.REST.eyes(facing);
    if (t < RELEASE) {
      Point2D at = inCup(frameX, floor, c, angle, left, held);
      stoneX = at.getX();
      stoneY = at.getY();
      if (t >= 700 && t < FIRE) {
        // Leans on the back of the frame until the catch lets go.
        pose = pose.squashed().eyes(Eyes.CLOSED).arms(Arm.DOWN, Arm.DOWN);
      } else if (t >= FIRE) {
        pose = pose.eyes(Eyes.WIDE).arms(Arm.OUT, Arm.OUT);
      }
    } else if (t < ClawdScene.LAND) {
      Point2D from = inCup(frameRest, floor, c, armAngle(RELEASE), left, held);
      double u = (t - RELEASE) / (double) (ClawdScene.LAND - RELEASE);
      double midY = (from.getY() + s.targetY()) / 2;
      double distance = Math.hypot(s.targetX() - from.getX(), s.targetY() - from.getY());
      double height = Math.max(s.square(), Math.min(distance * 0.5, midY - 3 * landed));
      stoneX = ClawdScene.lerp(from.getX(), s.targetX(), u);
      stoneY = ClawdScene.lerp(from.getY(), s.targetY(), u) - Math.sin(Math.PI * u) * height;
      // High up, closer to us: a little bigger at the top of its flight.
      radius = ClawdScene.lerp(held, landed, u) * (1 + 0.45 * Math.sin(Math.PI * u));
      pose = pose.eyes(Eyes.UP).arms(Arm.SIDE, Arm.SIDE);
    } else {
      stoneX = s.targetX();
      stoneY = s.targetY();
      radius = landed;
      alpha = t < exit ? 1 : Math.max(0, 1 - (t - exit) / 300.0);
      ripple = t < ClawdScene.LAND + 450 ? (t - ClawdScene.LAND) / 450.0 : -1;
      if (t < 2100) {
        boolean up = ((t - ClawdScene.LAND) / 160) % 2 == 0;
        pose = pose.eyes(Eyes.HAPPY).arms(up ? Arm.UP : Arm.HIGH, up ? Arm.HIGH : Arm.UP);
      }
    }
    Rig rig =
        new Rig(
            Double.NaN, Double.NaN, Double.NaN, frameX, floor, angle, left, Double.NaN, Double.NaN);
    return new Frame(
        true,
        clawdRest + shift,
        floor - lift,
        c,
        pose,
        Prop.NONE,
        -1,
        0,
        stoneX,
        stoneY,
        radius,
        alpha,
        ripple,
        -1,
        0,
        0,
        card,
        rig);
  }

  // ---- cloud ----

  /** Whether he holds the stone out to his right: his body then floats on the point's left. */
  private static boolean holdsRight(Stage s) {
    return s.targetX() >= s.width() / 2;
  }

  /** How far the stone drops. */
  private static double drop(Stage s, double c) {
    return Math.max(2.6 * s.square(), 9 * c);
  }

  private static double cloudStone(Stage s) {
    return landed(s) * 1.15;
  }

  /** His feet on the cloud at rest: the stone in his outstretched hand is right over the point. */
  private static double cloudFloor(Stage s, double c) {
    return s.targetY() - drop(s, c) + 6 * c - 0.6 * cloudStone(s);
  }

  /**
   * He glides in standing on a cloud, holding the stone out past its edge right over the point,
   * lets go, and the stone drops straight onto it; he waves and the cloud carries him up and away.
   */
  static Frame cloud(Stage s, long t, long total, double card) {
    double c = ClawdScene.cell(Kind.CLOUD_DROP, s.width());
    boolean holdRight = holdsRight(s);
    // The tip of his pointing arm is over the point.
    double x = holdRight ? s.targetX() - 18.5 * c : s.targetX() + 2.5 * c;
    double held = cloudStone(s);
    double floor = cloudFloor(s, c);
    double heldY = floor - 6 * c + 0.6 * held;
    double offstage = holdRight ? -(x + 19 * c + held) - c : s.width() + c - (x - 2.5 * c - held);
    long exit = total - 500;
    double shiftX = 0;
    double shiftY = 0;
    if (t < 700) {
      shiftX = (1 - ClawdScene.easeOut(t / 700.0)) * offstage;
    } else if (t >= exit) {
      double u = ClawdScene.easeIn((t - exit) / 500.0);
      shiftY = -u * (floor + (CLOUD_HEIGHT + 2) * c);
      shiftX = -u * offstage * 0.25;
    }
    double bob = Math.sin(t / 260.0) * 0.35 * c;
    double landed = landed(s);
    double stoneX;
    double stoneY;
    double radius = held;
    double alpha = 1;
    double ripple = -1;
    Eyes facing = holdRight ? Eyes.RIGHT : Eyes.LEFT;
    Pose pose = Pose.REST.eyes(facing);
    long letGo = 1050;
    if (t < letGo) {
      stoneX = s.targetX() + shiftX;
      stoneY = heldY + bob;
      pose =
          pose.arms(holdRight ? Arm.SIDE : Arm.POINT, holdRight ? Arm.POINT : Arm.SIDE)
              .eyes(t < 700 ? facing : Eyes.DOWN);
    } else if (t < ClawdScene.LAND) {
      double u = (t - letGo) / (double) (ClawdScene.LAND - letGo);
      double from = heldY + Math.sin(letGo / 260.0) * 0.35 * c;
      stoneX = s.targetX();
      stoneY = ClawdScene.lerp(from, s.targetY(), u * u);
      radius = ClawdScene.lerp(held, landed, u);
      pose = pose.eyes(Eyes.DOWN);
    } else {
      stoneX = s.targetX();
      stoneY = s.targetY();
      radius = landed;
      ripple = t < ClawdScene.LAND + 450 ? (t - ClawdScene.LAND) / 450.0 : -1;
      alpha = t < exit ? 1 : Math.max(0, 1 - (t - exit) / 300.0);
      if (t < 2100) {
        Arm waving = ((t - ClawdScene.LAND) / 220) % 2 == 0 ? Arm.HIGH : Arm.UP;
        pose =
            pose.eyes(Eyes.HAPPY)
                .arms(holdRight ? Arm.SIDE : waving, holdRight ? waving : Arm.SIDE);
      }
    }
    Rig rig =
        new Rig(
            Double.NaN,
            Double.NaN,
            Double.NaN,
            Double.NaN,
            Double.NaN,
            Double.NaN,
            false,
            x + shiftX,
            floor - 2.6 * c + bob + shiftY);
    return new Frame(
        true,
        x + shiftX,
        floor + bob + shiftY,
        c,
        pose,
        Prop.NONE,
        -1,
        0,
        stoneX,
        stoneY,
        radius,
        alpha,
        ripple,
        -1,
        0,
        0,
        card,
        rig);
  }

  // ---- dunk ----

  /** The stone he holds over his head (as {@link ClawdProps} draws it), in cells. */
  static final double HELD_RADIUS = 3.4;

  /** From his floor to the centre of the stone he holds over his head, in cells. */
  static final double HELD_ABOVE_FLOOR = ClawdSprite.ROWS + 1.6 + HELD_RADIUS * 0.6;

  /** From his floor to the top of that stone. */
  static final double DUNK_ABOVE_FLOOR = HELD_ABOVE_FLOOR + HELD_RADIUS;

  /** When he leaves the ground, reaches the top of his leap, and slams the stone down. */
  static final long TAKEOFF = 760;

  static final long APEX = 1150;
  static final long SLAM = 1250;

  /** Where the dunk happens, worked out once from the stage. */
  private static final class Dunk {
    /** Whether he runs in from the right: towards the board's middle, landing on the roomy side. */
    final boolean fromRight;

    /** The run's floor (the point's row), and his floor at the top of the leap. */
    final double runFloor;

    final double apexFloor;

    /** The centres of his body at take-off and where he lands, past the point. */
    final double takeoff;

    final double landing;

    Dunk(Stage s, double c) {
      fromRight = s.targetX() >= s.width() / 2;
      double towards = fromRight ? -1 : 1;
      runFloor = s.targetY() + s.square() * 0.45;
      apexFloor = runFloor - Math.max(3.2 * s.square(), 10 * c);
      double half = ClawdSprite.COLUMNS * c / 2;
      takeoff =
          Math.max(
              half - 2 * c,
              Math.min(s.width() - half + 2 * c, s.targetX() - towards * 2.5 * s.square()));
      landing = s.targetX() + towards * (6 * c + 0.6 * s.square());
    }
  }

  /**
   * He runs in holding the stone over his head, leaps, hangs over the point a moment and slams the
   * stone down onto it, lands past it, cheers and runs off.
   */
  static Frame dunk(Stage s, long t, long total, double card) {
    double c = ClawdScene.cell(Kind.DUNK, s.width());
    Dunk d = new Dunk(s, c);
    double cw = ClawdSprite.COLUMNS * c;
    double half = cw / 2;
    double towards = d.fromRight ? -1 : 1;
    double start = d.fromRight ? s.width() + half + 2 * c : -half - 2 * c;
    double end = d.fromRight ? -half - 2 * c : s.width() + half + 2 * c;
    long exit = total - 600;
    Prop held = s.blackStone() ? Prop.BLACK_STONE : Prop.WHITE_STONE;
    Eyes facing = d.fromRight ? Eyes.LEFT : Eyes.RIGHT;
    Pose pose = Pose.REST.eyes(facing);
    Prop prop = Prop.NONE;
    double centre;
    double floor;
    double landed = landed(s);
    double stoneX = s.targetX();
    double stoneY = s.targetY();
    double radius = landed;
    double alpha = 0;
    double ripple = -1;
    double knock = -1;
    if (t < 650) {
      centre = ClawdScene.lerp(start, d.takeoff, ClawdScene.easeOut(t / 650.0));
      floor = d.runFloor - Math.abs(Math.sin(t / 70.0)) * c * 0.8;
      prop = held;
      pose = pose.arms(Arm.UP, Arm.UP);
    } else if (t < TAKEOFF) {
      centre = d.takeoff;
      floor = d.runFloor;
      prop = held;
      pose = pose.arms(Arm.UP, Arm.UP).squashed();
    } else if (t < APEX) {
      double u = (t - TAKEOFF) / (double) (APEX - TAKEOFF);
      centre = ClawdScene.lerp(d.takeoff, s.targetX(), u);
      floor = ClawdScene.lerp(d.runFloor, d.apexFloor, Math.sin(u * Math.PI / 2));
      prop = held;
      pose = pose.arms(Arm.UP, Arm.UP).tucked();
    } else if (t < SLAM) {
      // Hangs over the point and winds up.
      centre = s.targetX();
      floor = d.apexFloor;
      prop = held;
      pose = pose.arms(Arm.HIGH, Arm.HIGH).tucked().eyes(Eyes.DOWN);
    } else if (t < ClawdScene.LAND) {
      double u = (t - SLAM) / (double) (ClawdScene.LAND - SLAM);
      centre = s.targetX() + (d.landing - s.targetX()) * 0.15 * u;
      floor = d.apexFloor + (d.runFloor - d.apexFloor) * 0.1 * u;
      double handsY = floor - HELD_ABOVE_FLOOR * c;
      stoneY = ClawdScene.lerp(handsY, s.targetY(), ClawdScene.easeIn(u));
      radius = ClawdScene.lerp(HELD_RADIUS * c, landed, u);
      alpha = 1;
      pose = pose.arms(Arm.DOWN, Arm.DOWN).tucked().eyes(Eyes.DOWN);
    } else {
      alpha = t < exit ? 1 : Math.max(0, 1 - (t - exit) / 300.0);
      ripple = t < ClawdScene.LAND + 450 ? (t - ClawdScene.LAND) / 450.0 : -1;
      knock = t < ClawdScene.LAND + 350 ? (t - ClawdScene.LAND) / 350.0 : -1;
      long down = ClawdScene.LAND + 300;
      double fallFrom = d.apexFloor + (d.runFloor - d.apexFloor) * 0.1;
      double driftFrom = s.targetX() + (d.landing - s.targetX()) * 0.15;
      if (t < down) {
        double u = (t - ClawdScene.LAND) / 300.0;
        centre = ClawdScene.lerp(driftFrom, d.landing, u);
        floor = ClawdScene.lerp(fallFrom, d.runFloor, u * u);
        pose = pose.arms(Arm.UP, Arm.UP).eyes(Eyes.HAPPY);
      } else if (t < exit) {
        centre = d.landing;
        floor = d.runFloor;
        if (t < down + 120) {
          pose = pose.squashed().eyes(Eyes.HAPPY);
        } else if (t < 2300) {
          boolean up = ((t - down) / 160) % 2 == 0;
          pose = pose.eyes(Eyes.HAPPY).arms(up ? Arm.UP : Arm.HIGH, up ? Arm.HIGH : Arm.UP);
        }
      } else {
        double u = (t - exit) / 600.0;
        centre = ClawdScene.lerp(d.landing, end, ClawdScene.easeIn(u));
        floor = d.runFloor - Math.abs(Math.sin(t / 70.0)) * c * 0.8;
      }
    }
    return new Frame(
        true,
        centre - half,
        floor,
        c,
        pose,
        prop,
        -1,
        0,
        stoneX,
        stoneY,
        radius,
        alpha,
        ripple,
        knock,
        s.targetX(),
        s.targetY(),
        card);
  }

  // ---- helpers ----

  /** What a frame's rig covers in board pixels, or null when it has none. */
  static Rectangle2D rigBounds(Frame f) {
    Rig rig = f.rig();
    double c = f.cell();
    Rectangle2D out = null;
    if (rig.reaching()) {
      out =
          new Rectangle2D.Double(
              rig.reachX(), rig.reachTop(), 2 * c, Math.max(0, rig.reachBottom() - rig.reachTop()));
    }
    if (rig.catapult()) {
      Rectangle2D frame =
          new Rectangle2D.Double(
              rig.catapultX() - c,
              rig.catapultFloor() - (PIVOT_Y + CATAPULT_ARM + 1.5) * c,
              (CATAPULT_WIDTH + 2) * c,
              (PIVOT_Y + CATAPULT_ARM + 2.5) * c);
      out = out == null ? frame : out.createUnion(frame);
    }
    if (rig.cloud()) {
      Rectangle2D cloud =
          new Rectangle2D.Double(
              rig.cloudX() - c, rig.cloudY() - c, (CLOUD_WIDTH + 2) * c, (CLOUD_HEIGHT + 2) * c);
      out = out == null ? cloud : out.createUnion(cloud);
    }
    return out;
  }

  /** The size of a stone on its point. */
  static double landed(Stage s) {
    return Math.max(3, s.square() * 0.48);
  }
}
