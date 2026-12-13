package featurecat.lizzie.gui;

import featurecat.lizzie.gui.ClawdKit.Kit;
import featurecat.lizzie.gui.ClawdSprite.Arm;
import featurecat.lizzie.gui.ClawdSprite.Eyes;
import featurecat.lizzie.gui.ClawdSprite.Mark;
import featurecat.lizzie.gui.ClawdSprite.Pose;
import java.util.ArrayList;
import java.util.List;

/**
 * What Clawd does on his perch in the main window, as pure timelines ({@link Clip}): a reaction to
 * what just happened on the board ({@link Act#BLUNDER}, a capture, a pass, the end of the game, a
 * finished analysis) or, while the player is away, a calm pastime (tea, a scroll, tai chi, a float
 * on a cloud). A clip says Clawd's pose, what he holds and where he stands at any moment; the
 * component only draws it, and tests need no clock.
 */
final class PerchMotion {
  /** Milliseconds between the frames of a hop, a walk or a toss. */
  static final long FRAME = 16;

  /** How far one step of a walk goes, in logical pixels, and how long it takes. */
  static final int STEP = ClawdSprite.UNIT;

  static final long STEP_MS = 150;

  enum Act {
    /** A game was opened: he walks in and waves. */
    ARRIVE,
    /** The move on the board lost a lot: a start, hands on his cheeks, then a slump. */
    BLUNDER,
    /** The only good move was found: two hops and a raised fist. */
    GREAT,
    /** Stones were taken: he holds one of them up. */
    CAPTURE,
    /** A pass: a shrug. */
    PASS,
    /** The last move of a finished game: a bow, then the winner's stone held up. */
    GAME_END,
    /** The whole game was analysed: he stamps a red seal beside him. */
    ANALYSED,
    /** Clicked: a happy hop and a heart. */
    PET,
    /** Woken by the player after dozing off. */
    WAKE,
    /** A move was played: he looks down at the board. */
    GLANCE,
    TEA,
    SCROLL,
    TAICHI,
    CLOUD,
    SWEEP,
    STRETCH,
    JUGGLE,
    /** A few steps to another spot on the perch. */
    STROLL;

    /** Whether this is a pastime for while the player is away. */
    boolean pastime() {
      return ordinal() >= TEA.ordinal();
    }
  }

  /** The pastimes; the calm 道 ones (tea, scroll, tai chi, cloud) twice as likely as the rest. */
  static final List<Act> PASTIMES =
      List.of(
          Act.TEA,
          Act.SCROLL,
          Act.TAICHI,
          Act.CLOUD,
          Act.TEA,
          Act.SCROLL,
          Act.TAICHI,
          Act.CLOUD,
          Act.SWEEP,
          Act.STRETCH,
          Act.JUGGLE);

  /**
   * One moment of a clip.
   *
   * @param x the left of Clawd's grid, in logical pixels from the perch's left edge
   * @param rise how many cells a tossed stone is above his hand
   */
  record Frame(Pose pose, Kit kit, int rise, int x) {}

  private static final Pose R = Pose.REST;
  private static final Pose HAPPY = R.eyes(Eyes.HAPPY);
  private static final Pose BLINK = R.eyes(Eyes.CLOSED);
  private static final Pose WATCH = R.eyes(Eyes.DOWN_LEFT);
  private static final Pose WAVE_OUT = HAPPY.arms(Arm.SIDE, Arm.UP);
  private static final Pose WAVE_IN = HAPPY.arms(Arm.SIDE, Arm.HIGH);
  private static final Pose CHEER = HAPPY.arms(Arm.UP, Arm.UP);
  private static final Pose HOLD = R.arms(Arm.SIDE, Arm.LIFT);

  /** How high Clawd stands on his cloud at the least: its lowest row is then on the floor. */
  static final int CLOUD_FLOOR = 6;

  private PerchMotion() {}

  /** Standing at {@code x}: blinks and glances at the board, mostly still. */
  static Clip rest(int x) {
    return new Script(x)
        .hold(3800, R)
        .hold(130, BLINK)
        .hold(4200, R)
        .hold(1400, WATCH)
        .hold(2600, R)
        .hold(120, BLINK)
        .hold(140, R)
        .hold(120, BLINK)
        .hold(5000, R)
        .hold(1100, R.eyes(Eyes.UP))
        .hold(2400, R)
        .hold(130, BLINK)
        .loop();
  }

  /** Dozing at {@code x} after the player has been away for long. */
  static Clip sleep(int x) {
    Pose asleep = R.eyes(Eyes.CLOSED);
    return new Script(x)
        .hold(700, asleep.mark(Mark.Z_INK))
        .hold(700, asleep.mark(Mark.Z_INK).rise(3))
        .hold(700, asleep.squashed().mark(Mark.Z_INK).rise(6))
        .hold(700, asleep.squashed().mark(Mark.Z_INK).rise(9))
        .hold(900, asleep)
        .hold(1400, asleep.squashed())
        .loop();
  }

  /**
   * The clip of {@code act} for Clawd standing at {@code x}.
   *
   * @param to where {@link Act#ARRIVE} and {@link Act#STROLL} end
   * @param blackStone the colour of the stone he holds up: the captured stones, the winner's stone,
   *     or the one he tosses; null for none
   */
  static Clip clip(Act act, int x, int to, Boolean blackStone) {
    Kit stone = blackStone == null ? Kit.NONE : blackStone ? Kit.STONE_BLACK : Kit.STONE_WHITE;
    Script s = new Script(x);
    switch (act) {
      case ARRIVE:
        // Pops up from behind the toolbar's edge, as in the AI Coach.
        return s.lift(360, R.lift(-(ClawdSprite.ROWS + 1) * ClawdSprite.UNIT), Kit.NONE, 0)
            .hold(90, R.squashed())
            .hold(140, R)
            .hold(170, WAVE_OUT)
            .hold(170, WAVE_IN)
            .hold(170, WAVE_OUT)
            .hold(170, WAVE_IN)
            .hold(170, WAVE_OUT)
            .hold(170, WAVE_IN)
            .hold(300, HAPPY)
            .once();
      case BLUNDER:
        Pose startled =
            R.eyes(Eyes.WIDE).arms(Arm.OUT, Arm.OUT).mark(Mark.BANG_BOLD, ClawdKit.SEAL);
        Pose slump = R.squashed().eyes(Eyes.DOWN).arms(Arm.DOWN, Arm.DOWN).mark(Mark.DROP_DEEP);
        return s.hold(70, R.squashed().eyes(Eyes.WIDE))
            .hop(200, startled.tucked(), Kit.NONE, 6)
            .hold(70, startled.squashed())
            .hold(60, startled.shift(-2))
            .hold(60, startled.shift(2))
            .hold(60, startled.shift(-2))
            .hold(60, startled.shift(2))
            .hold(700, startled.arms(Arm.LIFT, Arm.LIFT))
            .hold(1500, slump)
            .hold(130, slump.eyes(Eyes.CLOSED))
            .hold(700, slump)
            .once();
      case GREAT:
        return s.hold(90, HAPPY.squashed())
            .hop(400, CHEER.tucked().mark(Mark.SPARKLE_GOLD), Kit.NONE, 12)
            .hold(80, CHEER.squashed().mark(Mark.SPARKLE_GOLD_SMALL))
            .hop(340, CHEER.tucked().mark(Mark.SPARKLE_GOLD), Kit.NONE, 9)
            .hold(90, HAPPY.squashed().mark(Mark.SPARKLE_GOLD_SMALL))
            .hold(800, HAPPY.arms(Arm.SIDE, Arm.LIFT).mark(Mark.SPARKLE_GOLD))
            .once();
      case CAPTURE:
        return s.hold(320, WATCH)
            .hold(140, WATCH.squashed().arms(Arm.SIDE, Arm.DOWN))
            .hop(320, HAPPY.tucked().arms(Arm.SIDE, Arm.LIFT), stone, 6)
            .hold(1100, HAPPY.arms(Arm.SIDE, Arm.LIFT), stone)
            .hold(130, HOLD.eyes(Eyes.CLOSED), stone)
            .hold(500, HOLD, stone)
            .once();
      case PASS:
        return s.hold(400, R.eyes(Eyes.LEFT))
            .hold(
                1300, R.squashed().eyes(Eyes.UP_RIGHT).arms(Arm.LIFT, Arm.LIFT).mark(Mark.DOTS_INK))
            .hold(300, R)
            .once();
      case GAME_END:
        s.hold(300, R)
            .hold(900, R.squashed().eyes(Eyes.CLOSED).arms(Arm.DOWN, Arm.DOWN).lift(-3))
            .hold(300, R);
        if (stone != Kit.NONE) {
          s.hop(320, HAPPY.tucked().arms(Arm.SIDE, Arm.LIFT), stone, 8)
              .hold(1500, HAPPY.arms(Arm.SIDE, Arm.LIFT).mark(Mark.SPARKLE_GOLD), stone)
              .hold(260, HAPPY.arms(Arm.SIDE, Arm.LIFT).mark(Mark.SPARKLE_GOLD_SMALL), stone)
              .hold(600, HAPPY.arms(Arm.SIDE, Arm.LIFT), stone);
        }
        return s.once();
      case ANALYSED:
        return s.hold(600, R.eyes(Eyes.UP_RIGHT).arms(Arm.SIDE, Arm.HIGH), Kit.STAMP_UP)
            .hold(120, R.squashed().eyes(Eyes.WIDE).arms(Arm.SIDE, Arm.DOWN), Kit.STAMP_DOWN)
            .hold(320, R.squashed().eyes(Eyes.HAPPY).arms(Arm.SIDE, Arm.DOWN), Kit.STAMP_DOWN)
            .hold(900, HAPPY.arms(Arm.SIDE, Arm.HIGH), Kit.STAMP_UP_SEAL)
            .hold(1600, R.eyes(Eyes.DOWN_RIGHT), Kit.SEAL)
            .once();
      case PET:
        return s.hold(70, HAPPY.squashed())
            .hop(300, HAPPY.tucked().mark(Mark.HEART), Kit.NONE, 10)
            .hold(70, HAPPY.squashed().mark(Mark.HEART))
            .hold(700, HAPPY.mark(Mark.HEART))
            .once();
      case WAKE:
        return s.hold(320, R.eyes(Eyes.WIDE)).hold(130, BLINK).hold(300, R).once();
      case GLANCE:
        // Leans a step toward the board to look.
        return s.hold(250, WATCH.squashed())
            .hold(1400, WATCH.shift(-6))
            .hold(120, BLINK.shift(-6))
            .hold(200, WATCH.shift(-3))
            .once();
      case TEA:
        Pose sip = R.eyes(Eyes.CLOSED).arms(Arm.SIDE, Arm.LIFT);
        return s.hold(500, HOLD, Kit.CUP_STEAM_A)
            .hold(800, HOLD, Kit.CUP_STEAM_B)
            .hold(800, HOLD, Kit.CUP_STEAM_A)
            .hold(1300, sip, Kit.CUP_SIP)
            .hold(900, HAPPY.arms(Arm.SIDE, Arm.LIFT), Kit.CUP_STEAM_B)
            .hold(900, HOLD.eyes(Eyes.DOWN_LEFT), Kit.CUP_STEAM_A)
            .hold(900, HOLD.eyes(Eyes.DOWN_LEFT), Kit.CUP_STEAM_B)
            .hold(1300, sip, Kit.CUP_SIP)
            .hold(700, HAPPY.arms(Arm.SIDE, Arm.LIFT), Kit.CUP_STEAM_A)
            .once();
      case SCROLL:
        return s.hold(300, R.eyes(Eyes.DOWN), Kit.SCROLL_SHUT)
            .hold(1500, R.eyes(Eyes.DOWN_LEFT), Kit.SCROLL)
            .hold(1000, R.eyes(Eyes.DOWN), Kit.SCROLL)
            .hold(1500, R.eyes(Eyes.DOWN_RIGHT), Kit.SCROLL)
            .hold(130, BLINK, Kit.SCROLL)
            .hold(1500, R.eyes(Eyes.DOWN_LEFT), Kit.SCROLL)
            .hold(1500, R.eyes(Eyes.DOWN_RIGHT), Kit.SCROLL)
            .hold(700, HAPPY, Kit.SCROLL)
            .hold(300, R, Kit.SCROLL_SHUT)
            .once();
      case TAICHI:
        Pose calm = R.eyes(Eyes.CLOSED);
        return s.hold(600, calm)
            .hold(900, calm.arms(Arm.OUT, Arm.OUT))
            .hold(900, calm.arms(Arm.UP, Arm.UP).lift(2))
            .hold(1000, calm.squashed().arms(Arm.POINT, Arm.DOWN).shift(-3))
            .hold(1000, calm.squashed().arms(Arm.DOWN, Arm.POINT).shift(3))
            .hold(1400, calm.tucked().arms(Arm.OUT, Arm.HIGH).lift(3))
            .hold(1000, calm.arms(Arm.REACH, Arm.REACH))
            .hold(400, calm.arms(Arm.OUT, Arm.OUT))
            .hold(900, calm.squashed().arms(Arm.DOWN, Arm.DOWN))
            .hold(500, calm)
            .hold(300, R)
            .once();
      case CLOUD:
        Pose still = R.eyes(Eyes.CLOSED).arms(Arm.DOWN, Arm.DOWN);
        // He hops onto the cloud and off it again, so it is never shown cut off by the floor.
        return s.hold(400, R.eyes(Eyes.DOWN))
            .hold(90, R.eyes(Eyes.DOWN).squashed())
            .lift(220, R.eyes(Eyes.UP).tucked(), Kit.NONE, CLOUD_FLOOR)
            .hold(110, still.squashed().lift(CLOUD_FLOOR), Kit.CLOUD)
            .lift(900, still.lift(CLOUD_FLOOR), Kit.CLOUD, 9)
            .hold(2200, still.lift(9), Kit.CLOUD)
            .hold(1200, still.lift(8), Kit.CLOUD)
            .hold(2200, still.lift(9), Kit.CLOUD)
            .lift(700, still.lift(9), Kit.CLOUD, CLOUD_FLOOR)
            .hold(300, HAPPY.lift(CLOUD_FLOOR), Kit.CLOUD)
            .lift(200, HAPPY.tucked().lift(CLOUD_FLOOR), Kit.NONE, 0)
            .hold(90, HAPPY.squashed())
            .hold(400, HAPPY)
            .once();
      case SWEEP:
        Pose sweeping = R.eyes(Eyes.DOWN_RIGHT).arms(Arm.SIDE, Arm.DOWN);
        for (int stroke = 0; stroke < 8; stroke++) {
          boolean out = stroke % 2 == 0;
          s.hold(300, sweeping.shift(out ? 1 : 0), out ? Kit.BROOM_B : Kit.BROOM_A);
        }
        return s.hold(600, HAPPY.arms(Arm.SIDE, Arm.DOWN), Kit.BROOM_A).once();
      case STRETCH:
        return s.lift(900, BLINK.arms(Arm.UP, Arm.UP).tucked(), Kit.NONE, 3)
            .hold(400, BLINK.arms(Arm.HIGH, Arm.HIGH).tucked().lift(3))
            .lift(300, BLINK.squashed().arms(Arm.DOWN, Arm.DOWN).lift(3), Kit.NONE, 0)
            .hold(700, HAPPY)
            .once();
      case JUGGLE:
        Kit ball = stone == Kit.NONE ? Kit.STONE_BLACK : stone;
        Pose look = HOLD.eyes(Eyes.UP_RIGHT);
        return s.hold(500, look, ball)
            .toss(420, look, ball, 0, 7)
            .toss(420, look, ball, 7, 0)
            .hold(90, HOLD.squashed(), ball)
            .hold(300, look, ball)
            .toss(380, look, ball, 0, 6)
            .toss(380, look, ball, 6, 0)
            .hold(90, HOLD.squashed(), ball)
            .hold(700, HAPPY.arms(Arm.SIDE, Arm.LIFT), ball)
            .once();
      case STROLL:
      default:
        Eyes facing = to < x ? Eyes.LEFT : Eyes.RIGHT;
        return s.walk(to).hold(400, R.eyes(facing)).once();
    }
  }

  /** Steps of a clip, played once (the last moment holds) or over and over. */
  static final class Clip {
    private final Step[] steps;
    private final boolean loop;
    private final int shift;
    final long total;

    private Clip(Step[] steps, boolean loop) {
      this(steps, loop, 0);
    }

    private Clip(Step[] steps, boolean loop, int shift) {
      this.steps = steps;
      this.loop = loop;
      this.shift = shift;
      long sum = 0;
      for (Step step : steps) {
        sum += step.ms;
      }
      this.total = sum;
    }

    /** The same clip played {@code dx} logical pixels further right (the perch was resized). */
    Clip shifted(int dx) {
      return dx == 0 ? this : new Clip(steps, loop, shift + dx);
    }

    boolean loops() {
      return loop;
    }

    /** Whether a clip played once has ended {@code t} milliseconds after it began. */
    boolean done(long t) {
      return !loop && t >= total;
    }

    Frame at(long t) {
      Frame frame = unshifted(t);
      return shift == 0
          ? frame
          : new Frame(frame.pose(), frame.kit(), frame.rise(), frame.x() + shift);
    }

    private Frame unshifted(long t) {
      long time = Math.max(0, t);
      time = loop ? time % total : Math.min(time, total);
      long start = 0;
      for (Step step : steps) {
        if (time < start + step.ms) {
          return step.at(time - start);
        }
        start += step.ms;
      }
      Step last = steps[steps.length - 1];
      return last.at(last.ms);
    }

    /** Milliseconds from {@code t} until the clip looks different, or until it ends. */
    long next(long t) {
      long time = Math.max(0, t);
      if (!loop && time >= total) {
        return Long.MAX_VALUE;
      }
      time = loop ? time % total : time;
      long start = 0;
      for (Step step : steps) {
        if (time < start + step.ms) {
          return step.next(time - start);
        }
        start += step.ms;
      }
      return 1;
    }

    /** Where Clawd stands when the clip ends. */
    int endX() {
      return steps[steps.length - 1].xTo + shift;
    }
  }

  /**
   * {@code pose} for {@code ms} milliseconds holding {@code kit}, while Clawd slides from {@code x}
   * to {@code xTo}, hops {@code hop} pixels high, sinks or floats to {@code liftTo} and the tossed
   * stone goes from {@code rise} to {@code riseTo} cells.
   */
  private record Step(
      long ms, Pose pose, Kit kit, int x, int xTo, int hop, int liftTo, int rise, int riseTo) {
    boolean moving() {
      return x != xTo || hop > 0 || liftTo != pose.lift() || rise != riseTo;
    }

    Frame at(long t) {
      double f = Math.max(0.0, Math.min(1.0, t / (double) ms));
      Pose result = pose;
      if (hop > 0 || liftTo != pose.lift()) {
        // Ease out when rising, ease in when coming down.
        double eased = liftTo > pose.lift() ? 1 - (1 - f) * (1 - f) : f * f;
        int lift = (int) Math.round(pose.lift() + (liftTo - pose.lift()) * eased);
        lift += (int) Math.round(hop * 4 * f * (1 - f));
        result = result.lift(lift);
      }
      int stoneRise = rise;
      if (rise != riseTo) {
        double eased = riseTo > rise ? 1 - (1 - f) * (1 - f) : f * f;
        stoneRise = (int) Math.round(rise + (riseTo - rise) * eased);
      }
      int at = (int) Math.round(x + (xTo - x) * f);
      return new Frame(result, kit, stoneRise, at);
    }

    long next(long t) {
      long left = Math.max(1, ms - t);
      return moving() ? Math.min(left, FRAME) : left;
    }
  }

  /** Builds a clip step by step, keeping track of where Clawd stands. */
  private static final class Script {
    private final List<Step> steps = new ArrayList<>();
    private int x;

    Script(int x) {
      this.x = x;
    }

    Script hold(long ms, Pose pose) {
      return hold(ms, pose, Kit.NONE);
    }

    Script hold(long ms, Pose pose, Kit kit) {
      steps.add(new Step(ms, pose, kit, x, x, 0, pose.lift(), 0, 0));
      return this;
    }

    Script hop(long ms, Pose pose, Kit kit, int height) {
      steps.add(new Step(ms, pose, kit, x, x, height, pose.lift(), 0, 0));
      return this;
    }

    Script lift(long ms, Pose pose, Kit kit, int to) {
      steps.add(new Step(ms, pose, kit, x, x, 0, to, 0, 0));
      return this;
    }

    Script toss(long ms, Pose pose, Kit kit, int from, int to) {
      steps.add(new Step(ms, pose, kit, x, x, 0, pose.lift(), from, to));
      return this;
    }

    /** Walks to {@code to}, one cell a step, the legs tucked on every other step. */
    Script walk(int to) {
      Eyes facing = to < x ? Eyes.LEFT : Eyes.RIGHT;
      int count = Math.abs(to - x) / STEP;
      int direction = Integer.signum(to - x);
      for (int i = 0; i < count; i++) {
        Pose pose = i % 2 == 0 ? R.eyes(facing).tucked().lift(1) : R.eyes(facing);
        int from = x;
        x += direction * STEP;
        steps.add(new Step(STEP_MS, pose, Kit.NONE, from, x, 0, pose.lift(), 0, 0));
      }
      if (x != to) {
        steps.add(new Step(STEP_MS, R.eyes(facing), Kit.NONE, x, to, 0, 0, 0, 0));
        x = to;
      }
      return this;
    }

    Clip once() {
      return new Clip(steps.toArray(new Step[0]), false);
    }

    Clip loop() {
      return new Clip(steps.toArray(new Step[0]), true);
    }
  }
}
