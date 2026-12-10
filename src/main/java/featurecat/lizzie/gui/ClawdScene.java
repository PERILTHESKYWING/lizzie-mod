package featurecat.lizzie.gui;

import featurecat.lizzie.gui.ClawdProps.Prop;
import featurecat.lizzie.gui.ClawdSprite.Arm;
import featurecat.lizzie.gui.ClawdSprite.Eyes;
import featurecat.lizzie.gui.ClawdSprite.Mark;
import featurecat.lizzie.gui.ClawdSprite.Pose;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/**
 * Clawd's short scenes over the board in Grill Me, as pure timelines: he dashes in and cuts the
 * board with a sword after a perfect answer, plays the engine's stone himself in a fight, knocks on
 * the screen from up close after a miss, and peeks in from the board's edge after a good or a close
 * answer. Each scene says where Clawd is, in what pose and with what in his hands at any moment,
 * and where its effects are, so the component only draws and tests need no Swing.
 */
final class ClawdScene {
  enum Kind {
    /** A perfect first answer: a dash, a leap and a slash across the board. */
    SLASH,
    /** A good answer: he pops up from below the board and waves. */
    PEEK_UP,
    /** A close answer: he leans in from the side and points at the board, puzzled. */
    PEEK_SIDE,
    /** A miss: up close, he knocks on the screen and shakes his head. */
    KNOCK,
    /** He carries a stone to a point and plays it: the engine's reply, or its move. */
    PLAY_STONE,
    /** Like a player across the board, he leans in from its far side and sets the stone down. */
    PLACE_BY_HAND,
    /** He wheels in a little catapult and launches the stone onto its point. */
    CATAPULT,
    /** He glides in on a cloud and drops the stone onto its point from above. */
    CLOUD_DROP,
    /** He runs in, leaps over the point and slams the stone down onto it. */
    DUNK;

    /** Whether the scene plays a stone on {@link Stage#targetX()}, {@link Stage#targetY()}. */
    boolean placesStone() {
      return this == PLAY_STONE
          || this == PLACE_BY_HAND
          || this == CATAPULT
          || this == CLOUD_DROP
          || this == DUNK;
    }
  }

  /** In every scene that plays a stone, when the stone lands on its point. */
  static final long LAND = 1350;

  private static final long OUT = 300;

  /**
   * Where a scene plays, in pixels from the board's top left.
   *
   * @param targetX the centre of the point a stone goes to, for {@link Kind#PLAY_STONE}
   * @param square the distance between two lines of the board
   * @param cardOnTop whether the line's card is on the top half
   * @param blackStone the colour of the stone Clawd plays
   */
  record Stage(
      double width,
      double height,
      double targetX,
      double targetY,
      double square,
      boolean cardOnTop,
      boolean blackStone) {}

  /**
   * One moment of a scene.
   *
   * @param x the left of Clawd's grid
   * @param floor where his feet rest
   * @param cell the size of one cell of his art
   * @param slash how much of the slash is drawn, 0 to 1, or -1 for none
   * @param afterglow how strongly the finished slash still shows, 0 to 1
   * @param stoneAlpha 0 for no loose stone, else how strongly it shows
   * @param ripple how far rings around the landed stone have spread, 0 to 1, or -1
   * @param knock how far the rings of the last knock on the screen have spread, 0 to 1, or -1
   * @param card how strongly the line's card shows, 0 to 1
   */
  record Frame(
      boolean clawd,
      double x,
      double floor,
      double cell,
      Pose pose,
      Prop prop,
      double slash,
      double afterglow,
      double stoneX,
      double stoneY,
      double stoneRadius,
      double stoneAlpha,
      double ripple,
      double knock,
      double knockX,
      double knockY,
      double card,
      Rig rig) {

    Frame(
        boolean clawd,
        double x,
        double floor,
        double cell,
        Pose pose,
        Prop prop,
        double slash,
        double afterglow,
        double stoneX,
        double stoneY,
        double stoneRadius,
        double stoneAlpha,
        double ripple,
        double knock,
        double knockX,
        double knockY,
        double card) {
      this(
          clawd,
          x,
          floor,
          cell,
          pose,
          prop,
          slash,
          afterglow,
          stoneX,
          stoneY,
          stoneRadius,
          stoneAlpha,
          ripple,
          knock,
          knockX,
          knockY,
          card,
          Rig.NONE);
    }

    /** Clawd's grid width and height. */
    double width() {
      return ClawdSprite.COLUMNS * cell;
    }

    double height() {
      return ClawdSprite.ROWS * cell;
    }
  }

  /**
   * What some scenes add around Clawd, in board pixels; NaN where a scene has none of it.
   *
   * @param reachX the left of his arm reaching down to the board, two cells wide
   * @param reachTop where that arm leaves his body
   * @param reachBottom where his hand is
   * @param catapultX the left of the catapult's frame
   * @param catapultFloor where its wheels rest
   * @param catapultAngle the angle of its throwing arm, in degrees, as it throws to the right
   * @param catapultLeft whether it throws to the left (its art mirrored)
   * @param cloudX the left of the cloud he rides
   * @param cloudY the top of that cloud
   */
  record Rig(
      double reachX,
      double reachTop,
      double reachBottom,
      double catapultX,
      double catapultFloor,
      double catapultAngle,
      boolean catapultLeft,
      double cloudX,
      double cloudY) {
    static final Rig NONE =
        new Rig(
            Double.NaN,
            Double.NaN,
            Double.NaN,
            Double.NaN,
            Double.NaN,
            Double.NaN,
            false,
            Double.NaN,
            Double.NaN);

    boolean reaching() {
      return !Double.isNaN(reachX);
    }

    boolean catapult() {
      return !Double.isNaN(catapultX);
    }

    boolean cloud() {
      return !Double.isNaN(cloudX);
    }
  }

  private ClawdScene() {}

  /** How long a scene runs; {@code hold} is extra time for a long line to be read. */
  static long duration(Kind kind, long hold) {
    long extra = Math.max(0, hold);
    switch (kind) {
      case SLASH:
        return 3000 + extra;
      case KNOCK:
        return 2900 + extra;
      case PLAY_STONE:
      case PLACE_BY_HAND:
      case CLOUD_DROP:
      case DUNK:
        return 3000 + extra;
      case CATAPULT:
        return 3300 + extra;
      case PEEK_UP:
      case PEEK_SIDE:
      default:
        return 2400 + extra;
    }
  }

  /** When the line's card comes in. */
  static long cardAt(Kind kind) {
    switch (kind) {
      case SLASH:
        return 950;
      case KNOCK:
        return 700;
      case PLAY_STONE:
      case PLACE_BY_HAND:
      case CATAPULT:
      case CLOUD_DROP:
      case DUNK:
        return 300;
      default:
        return 420;
    }
  }

  /** The size of a cell of Clawd's art in a scene, from the board's width. */
  static double cell(Kind kind, double boardWidth) {
    return kind == Kind.KNOCK
        ? Math.max(8, boardWidth / 34.0)
        : Math.max(4, Math.min(20, boardWidth / 76.0));
  }

  static Frame frame(Kind kind, Stage stage, long elapsed, long hold) {
    long total = duration(kind, hold);
    long t = Math.max(0, Math.min(elapsed, total));
    double card = cardAlpha(kind, t, total);
    switch (kind) {
      case SLASH:
        return slash(stage, t, total, card);
      case KNOCK:
        return knock(stage, t, total, card);
      case PLAY_STONE:
        return playStone(stage, t, total, card);
      case PLACE_BY_HAND:
        return ClawdStoneScenes.byHand(stage, t, total, card);
      case CATAPULT:
        return ClawdStoneScenes.catapult(stage, t, total, card);
      case CLOUD_DROP:
        return ClawdStoneScenes.cloud(stage, t, total, card);
      case DUNK:
        return ClawdStoneScenes.dunk(stage, t, total, card);
      case PEEK_SIDE:
        return peekSide(stage, t, total, card);
      case PEEK_UP:
      default:
        return peekUp(stage, t, total, card);
    }
  }

  private static double cardAlpha(Kind kind, long t, long total) {
    long in = cardAt(kind);
    if (t < in) {
      return 0;
    }
    if (t > total - OUT) {
      return Math.max(0, (total - t) / (double) OUT);
    }
    return Math.min(1, (t - in) / 160.0);
  }

  // ---- the scenes ----

  /** Where Clawd lands after the slash, as parts of the board's width and height. */
  private static final double SLASH_END = 0.40;

  private static final double SLASH_FLOOR = 0.72;

  private static Frame slash(Stage s, long t, long total, double card) {
    double c = cell(Kind.SLASH, s.width());
    double cw = ClawdSprite.COLUMNS * c;
    double floor = s.height() * SLASH_FLOOR;
    double start = s.width() * 0.10;
    double end = s.width() * SLASH_END;
    double x;
    double lift = 0;
    Prop prop = Prop.SWORD_UP;
    Pose pose = Pose.REST.eyes(Eyes.RIGHT);
    Arm left = Arm.SIDE;
    double slash = -1;
    double afterglow = 0;
    long exit = total - 450;
    if (t < 420) {
      x = lerp(-cw - 2 * c, start, easeOut(t / 420.0));
      lift = Math.abs(Math.sin(t / 55.0)) * c * 1.2;
      if (lift > c * 0.5) pose = pose.tucked();
    } else if (t < 620) {
      x = start;
      pose = pose.squashed();
    } else if (t < 900) {
      double u = (t - 620) / 280.0;
      x = lerp(start, end, easeInOut(u));
      lift = Math.sin(Math.PI * u) * s.height() * 0.2;
      pose = pose.tucked().eyes(Eyes.WIDE);
      prop = u < 0.45 ? Prop.SWORD_UP : u < 0.75 ? Prop.SWORD_FORWARD : Prop.SWORD_DOWN;
      left = Arm.OUT;
    } else if (t < 1050) {
      x = end;
      pose = pose.squashed().eyes(Eyes.HAPPY);
      prop = Prop.SWORD_DOWN;
    } else if (t < exit) {
      x = end;
      pose = pose.eyes(Eyes.HAPPY).mark(Mark.SPARKLE).rise((int) (((t - 1050) / 90) % 4));
      lift = ((t - 1050) / 400) % 2 == 0 ? 0 : c * 0.3;
    } else {
      double u = (t - exit) / 450.0;
      x = lerp(end, s.width() + 2 * c, easeIn(u));
      lift = Math.abs(Math.sin(u * Math.PI * 2)) * c * 1.5;
      pose = pose.tucked();
    }
    if (t >= 660 && t < 880) {
      slash = (t - 660) / 220.0;
    } else if (t >= 880) {
      slash = 1;
      afterglow = Math.max(0, 1 - (t - 880) / 620.0);
      if (afterglow <= 0) slash = -1;
    }
    pose = pose.arms(left, ClawdProps.arm(prop));
    return new Frame(
        true, x, floor - lift, c, pose, prop, slash, afterglow, 0, 0, 0, 0, -1, -1, 0, 0, card);
  }

  private static Frame peekUp(Stage s, long t, long total, double card) {
    double c = cell(Kind.PEEK_UP, s.width());
    double cw = ClawdSprite.COLUMNS * c;
    double x = s.width() - cw - s.width() * 0.05;
    double rest = s.height() + 2 * c;
    double hidden = 10 * c;
    double floor;
    Pose pose = Pose.REST;
    long exit = total - 320;
    if (t < 380) {
      floor = rest + (1 - easeOutBack(t / 380.0)) * hidden;
      pose = pose.eyes(Eyes.UP_LEFT);
    } else if (t < exit) {
      floor = rest;
      boolean wave = t >= 500 && t < 1500 && ((t - 500) / 250) % 2 == 0;
      pose =
          (t < 500 ? pose.eyes(Eyes.UP_LEFT) : pose.eyes(Eyes.HAPPY).mark(Mark.SPARKLE))
              .arms(Arm.SIDE, wave ? Arm.HIGH : Arm.UP);
    } else {
      floor = rest + easeIn((t - exit) / 320.0) * hidden;
      pose = pose.eyes(Eyes.HAPPY);
    }
    return new Frame(true, x, floor, c, pose, Prop.NONE, -1, 0, 0, 0, 0, 0, -1, -1, 0, 0, card);
  }

  private static Frame peekSide(Stage s, long t, long total, double card) {
    double c = cell(Kind.PEEK_SIDE, s.width());
    double cw = ClawdSprite.COLUMNS * c;
    double floor = s.height() * 0.58;
    double shown = s.width() - cw * 0.62;
    double x;
    Pose pose = Pose.REST.eyes(Eyes.LEFT);
    long exit = total - 320;
    if (t < 380) {
      x = lerp(s.width() + c, shown, easeOut(t / 380.0));
    } else if (t < exit) {
      x = shown;
      if (t < 1100) {
        pose = pose.arms(Arm.POINT, Arm.SIDE).mark(Mark.HUH, GrillMeStyle.BETTER);
      } else {
        pose = pose.arms(Arm.HIGH, Arm.SIDE).eyes(Eyes.UP_LEFT).mark(Mark.HUH, GrillMeStyle.BETTER);
      }
    } else {
      x = lerp(shown, s.width() + c, easeIn((t - exit) / 320.0));
    }
    return new Frame(true, x, floor, c, pose, Prop.NONE, -1, 0, 0, 0, 0, 0, -1, -1, 0, 0, card);
  }

  /** The knocks on the screen, in milliseconds from the start. */
  static final long[] KNOCKS = {650, 930, 1210};

  private static Frame knock(Stage s, long t, long total, double card) {
    double c = cell(Kind.KNOCK, s.width());
    double cw = ClawdSprite.COLUMNS * c;
    double x = (s.width() - cw) / 2 - c;
    // Up close: his whole body shows, his legs stay below the board's edge.
    double rest = s.height() + 2.2 * c;
    double hidden = 9 * c;
    long exit = total - 380;
    double floor;
    if (t < 400) {
      floor = rest + (1 - easeOut(t / 400.0)) * hidden;
    } else if (t < exit) {
      floor = rest;
    } else {
      floor = rest + easeIn((t - exit) / 380.0) * hidden;
    }
    Pose pose = Pose.REST.eyes(Eyes.UP);
    long first = KNOCKS[0];
    long last = KNOCKS[KNOCKS.length - 1];
    double knock = -1;
    double shift = 0;
    if (t >= first - 200 && t < last + 160) {
      // The claw raised between knocks, out against the glass on each one.
      pose = pose.arms(Arm.DOWN, Arm.HIGH).eyes(Eyes.WIDE);
      for (long at : KNOCKS) {
        if (t >= at && t < at + 360) {
          knock = (t - at) / 360.0;
        }
        if (t >= at && t < at + 140) {
          pose = pose.arms(Arm.DOWN, Arm.UP);
          if (t < at + 60) {
            shift = c * 0.2;
          }
        }
      }
    } else if (t >= last + 160 && t < 1950) {
      shift = ((t / 80) % 2 == 0 ? 1 : -1) * 0.3 * c;
      pose = pose.eyes(Eyes.CLOSED).mark(Mark.DROP);
    } else if (t >= 1950) {
      pose = pose.eyes(Eyes.DOWN);
    }
    // Where the claw of the raised arm meets the screen.
    double knockX = x + 17 * c;
    double knockY = floor - ClawdSprite.ROWS * c;
    return new Frame(
        true, x + shift, floor, c, pose, Prop.NONE, -1, 0, 0, 0, 0, 0, -1, knock, knockX, knockY,
        card);
  }

  private static Frame playStone(Stage s, long t, long total, double card) {
    double c = cell(Kind.PLAY_STONE, s.width());
    double cw = ClawdSprite.COLUMNS * c;
    double ch = ClawdSprite.ROWS * c;
    boolean fromLeft = s.targetX() >= s.width() / 2;
    double gap = s.square() * 0.9;
    double standX =
        fromLeft ? s.targetX() - gap - cw : s.targetX() + gap; // beside the point, facing it
    standX = Math.max(-cw * 0.3, Math.min(s.width() - cw * 0.7, standX));
    double startX = fromLeft ? -cw - 2 * c : s.width() + 2 * c;
    // On the point's row, or lower where the point is near the top, so he and the stone he
    // holds up stay in view.
    double floor =
        Math.min(s.height() + c, Math.max(s.targetY() + s.square() * 0.45, ch + 7.5 * c));
    Prop held = s.blackStone() ? Prop.BLACK_STONE : Prop.WHITE_STONE;
    Eyes facing = fromLeft ? Eyes.RIGHT : Eyes.LEFT;
    long exit = total - 600;
    double x;
    double lift = 0;
    Pose pose = Pose.REST.eyes(facing);
    Prop prop = Prop.NONE;
    double stoneX = 0;
    double stoneY = 0;
    double stoneRadius = 0;
    double stoneAlpha = 0;
    double ripple = -1;
    double handsX = standX + cw / 2;
    double handsY = floor - ch - c * 1.6 - c * 3.4 * 0.6;
    double landed = Math.max(3, s.square() * 0.48);
    if (t < 900) {
      x = lerp(startX, standX, easeOut(t / 900.0));
      lift = Math.abs(Math.sin(t / 70.0)) * c * 0.8;
      prop = held;
      pose = pose.arms(Arm.UP, Arm.UP);
    } else if (t < 1050) {
      x = standX;
      prop = held;
      pose = pose.arms(Arm.UP, Arm.UP).squashed();
    } else if (t < LAND) {
      x = standX;
      double u = (t - 1050) / (double) (LAND - 1050);
      stoneX = lerp(handsX, s.targetX(), u);
      stoneY = lerp(handsY, s.targetY(), u) - Math.sin(Math.PI * u) * s.square() * 2.2;
      stoneRadius = lerp(c * 3.4, landed, u);
      stoneAlpha = 1;
      pose = pose.arms(fromLeft ? Arm.SIDE : Arm.POINT, fromLeft ? Arm.POINT : Arm.SIDE);
    } else if (t < exit) {
      x = standX;
      stoneX = s.targetX();
      stoneY = s.targetY();
      stoneRadius = landed;
      stoneAlpha = 1; // it stays on its point; the board shows the same move under it
      ripple = t < LAND + 450 ? (t - LAND) / 450.0 : -1;
      boolean dust = t >= 1400 && t < 1800 && ((t - 1400) / 120) % 2 == 0;
      pose =
          pose.eyes(t < 1800 ? Eyes.HAPPY : Eyes.OPEN)
              .arms(dust ? Arm.DOWN : Arm.SIDE, dust ? Arm.DOWN : Arm.SIDE);
    } else {
      double u = (t - exit) / 600.0;
      x = lerp(standX, startX, easeIn(u));
      stoneX = s.targetX();
      stoneY = s.targetY();
      stoneRadius = landed;
      stoneAlpha = Math.max(0, 1 - u * 2);
      lift = Math.abs(Math.sin(t / 70.0)) * c * 0.8;
      pose = pose.eyes(fromLeft ? Eyes.LEFT : Eyes.RIGHT);
    }
    return new Frame(
        true,
        x,
        floor - lift,
        c,
        pose,
        prop,
        -1,
        0,
        stoneX,
        stoneY,
        stoneRadius,
        stoneAlpha,
        ripple,
        -1,
        0,
        0,
        card);
  }

  /** Clawd's body without arms, props or signs: what the line's card keeps clear of. */
  static Rectangle2D body(Frame f) {
    double c = f.cell();
    return new Rectangle2D.Double(f.x(), f.floor() - ClawdSprite.ROWS * c, f.width(), f.height());
  }

  /**
   * Everything Clawd can cover in {@code f}: his arms, a sword up to thirteen cells above his head
   * or nine past his hand, a stone over his head and the signs beside it.
   */
  static Rectangle2D reach(Frame f) {
    double c = f.cell();
    return new Rectangle2D.Double(f.x() - 9 * c, f.floor() - 25 * c, 41 * c, 28 * c);
  }

  /** Clawd while the line's card shows, for the card to keep clear of him. */
  static Frame resting(Kind kind, Stage stage, long hold) {
    return frame(kind, stage, cardAt(kind) + 500, hold);
  }

  /**
   * A point on the slash, {@code u} from 0 to 1: one wide sweep of the sword around the spot where
   * Clawd lands, from his upper left over the top to his lower right, the way the blade turns.
   */
  static Point2D slashPoint(Stage s, double u) {
    double t = Math.max(0, Math.min(1, u));
    double c = cell(Kind.SLASH, s.width());
    double cx = s.width() * SLASH_END + ClawdSprite.COLUMNS * c / 2;
    double cy = s.height() * SLASH_FLOOR - ClawdSprite.ROWS * c / 2;
    double angle = Math.toRadians(-165 + 210 * t);
    double rx = s.width() * 0.33;
    double ry = s.height() * 0.27;
    return new Point2D.Double(cx + Math.cos(angle) * rx, cy + Math.sin(angle) * ry);
  }

  /** The centre the slash sweeps around: the spot where Clawd lands. */
  static Point2D slashCentre(Stage s) {
    double c = cell(Kind.SLASH, s.width());
    return new Point2D.Double(
        s.width() * SLASH_END + ClawdSprite.COLUMNS * c / 2,
        s.height() * SLASH_FLOOR - ClawdSprite.ROWS * c / 2);
  }

  /** How thick the slash is at {@code u}: thin at both ends, thickest in the middle. */
  static double slashThickness(Stage s, double u) {
    double t = Math.max(0, Math.min(1, u));
    return Math.min(s.width(), s.height()) * 0.05 * Math.pow(Math.sin(Math.PI * t), 0.7);
  }

  // ---- easing ----

  static double lerp(double a, double b, double t) {
    return a + (b - a) * Math.max(0, Math.min(1, t));
  }

  static double easeOut(double t) {
    double u = 1 - Math.max(0, Math.min(1, t));
    return 1 - u * u * u;
  }

  static double easeIn(double t) {
    double u = Math.max(0, Math.min(1, t));
    return u * u * u;
  }

  static double easeInOut(double t) {
    double u = Math.max(0, Math.min(1, t));
    return u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2;
  }

  static double easeOutBack(double t) {
    double u = Math.max(0, Math.min(1, t));
    double c1 = 1.70158;
    double c3 = c1 + 1;
    return 1 + c3 * Math.pow(u - 1, 3) + c1 * Math.pow(u - 1, 2);
  }
}
