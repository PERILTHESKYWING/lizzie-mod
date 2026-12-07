package featurecat.lizzie.gui;

import featurecat.lizzie.gui.ClawdSprite.Arm;
import featurecat.lizzie.gui.ClawdSprite.Eyes;
import featurecat.lizzie.gui.ClawdSprite.Mark;
import featurecat.lizzie.gui.ClawdSprite.Pose;
import featurecat.lizzie.training.MoveVerdict;
import java.awt.Color;

/**
 * What Clawd does and when: a calm loop for each moment of the game ({@link Mood}) and a short
 * reaction to what just happened ({@link Act}). The loops change at most a few times a second and
 * mostly stand still for seconds; only hops are drawn frame by frame. Everything here is a pure
 * function of the panel's state and the time, so tests need no clock.
 */
final class ClawdMotion {
  /** Milliseconds between the frames of a hop. */
  static final long FRAME = 16;

  /** How long Clawd waits on the player's turn before it dozes off. */
  static final long SLEEP_AFTER = 90_000;

  /** How far below its resting place Clawd hides before it pops up. */
  static final int HIDDEN_LIFT = -(ClawdSprite.ROWS + 1) * ClawdSprite.UNIT;

  /** Logical pixels above the resting head that hops, raised arms and signs may use. */
  static final int HEADROOM = 16;

  /** The loop for the moment of the game. */
  enum Mood {
    /** The player's turn: blinks, glances at the board, dozes off after a long think. */
    IDLE,
    /** The AI is thinking or the move is being rated: watches the board. */
    THINKING,
    /** A blunder waits for the player's decision. */
    WORRIED,
    /** A hint is open: points at the board. */
    HINT,
    WON,
    LOST
  }

  /** A one-off reaction; when it ends Clawd goes back to its {@link Mood}. */
  enum Act {
    /** Pops up and waves when a game starts or Clawd is turned back on. */
    HELLO,
    /** A good move: a happy squint. */
    NOD,
    /** A brilliant move: two hops with sparkles. */
    STAR,
    /** A slow or dubious move: a puzzled question mark. */
    HMM,
    /** A blunder: a startled jump. */
    OOPS,
    /** The player won: hops in a shower of confetti. */
    WIN,
    /** The player lost: a kind wave with a heart. */
    CHEER_UP,
    /** Clicked: a happy hop and a heart. */
    PET,
    /** Waves goodbye and ducks behind the buttons when turned off. */
    BYE
  }

  private static final Pose R = Pose.REST;
  private static final Pose HAPPY = R.eyes(Eyes.HAPPY);
  private static final Pose BLINK = R.eyes(Eyes.CLOSED);

  private static final Timeline IDLE =
      Timeline.loop(
          step(3800, R),
          step(130, BLINK),
          step(4600, R),
          step(1500, R.eyes(Eyes.LEFT)),
          step(2400, R),
          step(120, BLINK),
          step(140, R),
          step(120, BLINK),
          step(5200, R),
          step(1100, R.eyes(Eyes.UP)),
          step(2600, R),
          step(130, BLINK));

  private static final Pose ASLEEP = R.eyes(Eyes.CLOSED);
  private static final Timeline SLEEP =
      Timeline.loop(
          step(1400, ASLEEP.mark(Mark.Z)).rise(0, 6),
          step(1400, ASLEEP.squashed().mark(Mark.Z).rise(6)).rise(6, 12),
          step(900, ASLEEP),
          step(1400, ASLEEP.squashed()));

  private static final Pose WATCHING = R.eyes(Eyes.LEFT);

  /** Scratching its head while the AI takes its time. */
  private static final Pose PONDERING = R.eyes(Eyes.UP_LEFT).arms(Arm.SIDE, Arm.HIGH);

  /**
   * Watches the board; on a long think it scratches its head while the dots cycle twice, then holds
   * still with the dots shown, so a long think does not keep moving.
   */
  private static final Timeline THINKING =
      Timeline.introThenLoop(
          new Step[] {
            step(2600, WATCHING),
            step(120, BLINK),
            step(600, PONDERING.mark(Mark.DOTS_1)),
            step(600, PONDERING.mark(Mark.DOTS_2)),
            step(600, PONDERING.mark(Mark.DOTS_3)),
            step(600, PONDERING.mark(Mark.DOTS_1)),
            step(600, PONDERING.mark(Mark.DOTS_2))
          },
          step(5000, PONDERING.mark(Mark.DOTS_3)),
          step(130, PONDERING.eyes(Eyes.CLOSED).mark(Mark.DOTS_3)));

  /** Slumped, eyes down, arms hanging, a sweat drop. */
  private static final Pose SWEATING =
      R.squashed().eyes(Eyes.DOWN).arms(Arm.DOWN, Arm.DOWN).mark(Mark.DROP);

  /** The sweat drop slides down once, then Clawd holds still but for a blink and a glance. */
  private static final Timeline WORRIED =
      Timeline.introThenLoop(
          new Step[] {step(1500, SWEATING).rise(0, -3)},
          step(4200, SWEATING.rise(-3)),
          step(130, SWEATING.eyes(Eyes.CLOSED).rise(-3)),
          step(4200, SWEATING.rise(-3)),
          step(1400, SWEATING.eyes(Eyes.LEFT).rise(-3)));

  private static final Pose POINTING = R.eyes(Eyes.LEFT).arms(Arm.POINT, Arm.SIDE).mark(Mark.BULB);

  private static final Timeline HINT =
      Timeline.loop(step(3400, POINTING), step(130, POINTING.eyes(Eyes.CLOSED)));

  private static final Timeline LOST =
      Timeline.loop(
          step(2800, R.eyes(Eyes.DOWN)), step(130, BLINK), step(4200, R), step(130, BLINK));

  private static final Timeline WON =
      Timeline.loop(
          step(2600, HAPPY),
          step(260, HAPPY.mark(Mark.SPARKLE_SMALL)),
          step(260, HAPPY.mark(Mark.SPARKLE)),
          step(260, HAPPY.mark(Mark.SPARKLE_SMALL)),
          step(3400, R),
          step(130, BLINK));

  private static final Pose WAVE_OUT = HAPPY.arms(Arm.SIDE, Arm.UP);
  private static final Pose WAVE_IN = HAPPY.arms(Arm.SIDE, Arm.HIGH);

  private static final Timeline HELLO =
      Timeline.once(
          step(320, R.lift(HIDDEN_LIFT)).lift(0),
          step(140, R),
          step(170, WAVE_OUT),
          step(170, WAVE_IN),
          step(170, WAVE_OUT),
          step(170, WAVE_IN),
          step(170, WAVE_OUT),
          step(170, WAVE_IN),
          step(300, HAPPY));

  private static final Timeline NOD = Timeline.once(step(140, HAPPY.squashed()), step(760, HAPPY));

  private static final Pose CHEER = HAPPY.arms(Arm.UP, Arm.UP);
  private static final Timeline STAR =
      Timeline.once(
          step(90, HAPPY.squashed()),
          step(400, CHEER.tucked().mark(Mark.SPARKLE)).hop(12),
          step(80, CHEER.squashed().mark(Mark.SPARKLE_SMALL)),
          step(340, CHEER.tucked().mark(Mark.SPARKLE)).hop(9),
          step(90, HAPPY.squashed().mark(Mark.SPARKLE_SMALL)),
          step(650, HAPPY.mark(Mark.SPARKLE)));

  private static final Timeline HMM =
      Timeline.once(step(700, R.eyes(Eyes.UP).mark(Mark.HUH)), step(800, R.mark(Mark.HUH)));

  private static final Pose STARTLED = R.eyes(Eyes.WIDE).arms(Arm.OUT, Arm.OUT).mark(Mark.BANG);
  private static final Timeline OOPS =
      Timeline.once(
          step(70, R.squashed().eyes(Eyes.WIDE)),
          step(200, STARTLED.tucked()).hop(6),
          step(60, STARTLED.shift(-2)),
          step(60, STARTLED.shift(2)),
          step(60, STARTLED.shift(-2)),
          step(60, STARTLED.shift(2)),
          step(700, STARTLED),
          step(300, R.eyes(Eyes.WIDE).mark(Mark.BANG)));

  private static final Pose CONFETTI = CHEER.mark(Mark.CONFETTI);
  private static final Timeline WIN =
      Timeline.once(
          step(90, CONFETTI.squashed()).rise(0, 2),
          step(380, CONFETTI.tucked().rise(2)).hop(12).rise(2, 12),
          step(80, CONFETTI.squashed().rise(12)).rise(12, 15),
          step(340, CONFETTI.tucked().rise(15)).hop(10).rise(15, 26),
          step(80, CONFETTI.squashed().rise(26)).rise(26, 29),
          step(500, CONFETTI.rise(29)).rise(29, 54),
          step(300, HAPPY.arms(Arm.UP, Arm.UP)));

  private static final Pose WAVE_HEART_OUT = WAVE_OUT.mark(Mark.HEART);
  private static final Pose WAVE_HEART_IN = WAVE_IN.mark(Mark.HEART);
  private static final Timeline CHEER_UP =
      Timeline.once(
          step(900, R.eyes(Eyes.DOWN)),
          step(170, WAVE_HEART_OUT).rise(0, 1),
          step(170, WAVE_HEART_IN.rise(1)).rise(1, 2),
          step(170, WAVE_HEART_OUT.rise(2)).rise(2, 3),
          step(170, WAVE_HEART_IN.rise(3)).rise(3, 4),
          step(500, HAPPY.mark(Mark.HEART).rise(4)).rise(4, 8));

  private static final Timeline PET =
      Timeline.once(
          step(70, HAPPY.squashed()),
          step(300, HAPPY.tucked().mark(Mark.HEART)).hop(10).rise(0, 5),
          step(70, HAPPY.squashed().mark(Mark.HEART).rise(5)).rise(5, 6),
          step(700, HAPPY.mark(Mark.HEART).rise(6)).rise(6, 12));

  private static final Timeline BYE =
      Timeline.once(
          step(170, WAVE_OUT),
          step(170, WAVE_IN),
          step(170, WAVE_OUT),
          step(170, WAVE_IN),
          step(280, R).lift(HIDDEN_LIFT));

  private ClawdMotion() {}

  /** The loop for what the panel shows now. */
  static Mood mood(CoachPanelState state) {
    if (state.summary() != null) {
      return state.summary().won() ? Mood.WON : Mood.LOST;
    }
    if (state.prompt() != null) {
      return state.prompt().warm() ? Mood.WORRIED : Mood.HINT;
    }
    switch (state.tone()) {
      case ACTIVE:
        return state.moveCard() != null && state.moveCard().judging() ? Mood.THINKING : Mood.IDLE;
      case WAITING:
      case WARNING:
        return Mood.THINKING;
      case ALERT:
        return Mood.WORRIED;
      case DONE:
      default:
        return Mood.IDLE;
    }
  }

  /**
   * What Clawd reacts to between two states the panel showed, or null.
   *
   * @param before the previous state, or null when the game has just started
   */
  static Act reaction(CoachPanelState before, CoachPanelState after) {
    if (before == null || before == CoachPanelState.EMPTY) {
      return Act.HELLO;
    }
    if (before.summary() == null && after.summary() != null) {
      return after.summary().won() ? Act.WIN : Act.CHEER_UP;
    }
    boolean decisionOpened =
        after.prompt() != null
            && after.prompt().warm()
            && (before.prompt() == null || !before.prompt().warm());
    if (decisionOpened) {
      return Act.OOPS;
    }
    MoveVerdict verdict = newVerdict(before.moveCard(), after.moveCard());
    if (verdict == null) {
      return null;
    }
    switch (verdict) {
      case BRILLIANT:
        return Act.STAR;
      case SLOW:
      case PROBLEM:
        return Act.HMM;
      case BLUNDER:
        return Act.OOPS;
      case GOOD:
      default:
        return Act.NOD;
    }
  }

  /** The verdict of a move rated since {@code before}, or null. */
  private static MoveVerdict newVerdict(
      CoachPanelState.MoveCard before, CoachPanelState.MoveCard after) {
    if (after == null || after.verdict() == null) {
      return null;
    }
    boolean same =
        before != null
            && before.verdict() != null
            && java.util.Objects.equals(before.move(), after.move());
    return same ? null : after.verdict();
  }

  /** Clawd in {@code mood}, {@code elapsed} milliseconds after it began. */
  static Pose pose(Mood mood, long elapsed) {
    if (mood == Mood.IDLE && elapsed >= SLEEP_AFTER) {
      return SLEEP.at(elapsed - SLEEP_AFTER);
    }
    return timeline(mood).at(elapsed);
  }

  /** Milliseconds until the pose of {@code mood} next changes. */
  static long next(Mood mood, long elapsed) {
    if (mood == Mood.IDLE) {
      return elapsed >= SLEEP_AFTER
          ? SLEEP.next(elapsed - SLEEP_AFTER)
          : Math.min(IDLE.next(elapsed), SLEEP_AFTER - elapsed);
    }
    return timeline(mood).next(elapsed);
  }

  /**
   * Clawd during {@code act}, {@code elapsed} milliseconds in.
   *
   * @param markColor the colour of a question or exclamation mark
   */
  static Pose pose(Act act, long elapsed, Color markColor) {
    Pose pose = timeline(act).at(elapsed);
    return pose.markColor() == null && markColor != null ? pose.mark(pose.mark(), markColor) : pose;
  }

  /** Milliseconds until the pose of {@code act} next changes. */
  static long next(Act act, long elapsed) {
    return timeline(act).next(elapsed);
  }

  static long duration(Act act) {
    return timeline(act).total;
  }

  private static Timeline timeline(Mood mood) {
    switch (mood) {
      case THINKING:
        return THINKING;
      case WORRIED:
        return WORRIED;
      case HINT:
        return HINT;
      case WON:
        return WON;
      case LOST:
        return LOST;
      case IDLE:
      default:
        return IDLE;
    }
  }

  private static Timeline timeline(Act act) {
    switch (act) {
      case HELLO:
        return HELLO;
      case NOD:
        return NOD;
      case STAR:
        return STAR;
      case HMM:
        return HMM;
      case OOPS:
        return OOPS;
      case WIN:
        return WIN;
      case CHEER_UP:
        return CHEER_UP;
      case PET:
        return PET;
      case BYE:
      default:
        return BYE;
    }
  }

  private static Step step(long ms, Pose pose) {
    return new Step(ms, pose, 0, pose.lift(), pose.markRise());
  }

  /**
   * One stretch of a timeline: {@code pose} for {@code ms} milliseconds, optionally hopping (a
   * parabola {@code hop} pixels high), sliding to {@code liftTo} or floating the mark to {@code
   * riseTo} along the way.
   */
  private record Step(long ms, Pose pose, int hop, int liftTo, int riseTo) {
    Step hop(int height) {
      return new Step(ms, pose, height, liftTo, riseTo);
    }

    Step lift(int to) {
      return new Step(ms, pose, hop, to, riseTo);
    }

    Step rise(int from, int to) {
      return new Step(ms, pose.rise(from), hop, liftTo, to);
    }

    boolean moving() {
      return hop > 0 || liftTo != pose.lift();
    }

    Pose at(long t) {
      double f = Math.max(0.0, Math.min(1.0, t / (double) ms));
      Pose result = pose;
      if (moving()) {
        // Ease out when sliding up into view, ease in when ducking away.
        double eased = liftTo > pose.lift() ? 1 - (1 - f) * (1 - f) : f * f;
        int lift = (int) Math.round(pose.lift() + (liftTo - pose.lift()) * eased);
        lift += (int) Math.round(hop * 4 * f * (1 - f));
        result = result.lift(lift);
      }
      if (riseTo != pose.markRise()) {
        result = result.rise((int) Math.round(pose.markRise() + (riseTo - pose.markRise()) * f));
      }
      return result;
    }

    /** Milliseconds from {@code t} until this step looks different, at most to its end. */
    long next(long t) {
      long left = Math.max(1, ms - t);
      if (moving()) {
        return Math.min(left, FRAME);
      }
      if (riseTo != pose.markRise()) {
        return Math.min(left, Math.max(FRAME, ms / Math.abs(riseTo - pose.markRise())));
      }
      return left;
    }
  }

  /** Steps played once (the last pose holds), or an intro followed by a loop. */
  private static final class Timeline {
    private final Step[] intro;
    private final Step[] loop;
    private final long introLength;
    private final long loopLength;
    final long total;

    private Timeline(Step[] intro, Step[] loop) {
      this.intro = intro;
      this.loop = loop;
      this.introLength = length(intro);
      this.loopLength = length(loop);
      this.total = introLength + loopLength;
    }

    static Timeline once(Step... steps) {
      return new Timeline(steps, new Step[0]);
    }

    static Timeline loop(Step... steps) {
      return new Timeline(new Step[0], steps);
    }

    static Timeline introThenLoop(Step[] intro, Step... loop) {
      return new Timeline(intro, loop);
    }

    Pose at(long t) {
      Located located = locate(t);
      return located.step.at(located.offset);
    }

    long next(long t) {
      Located located = locate(t);
      if (loop.length == 0 && t >= introLength) {
        return Long.MAX_VALUE;
      }
      return located.step.next(located.offset);
    }

    private Located locate(long t) {
      long time = Math.max(0, t);
      if (time < introLength || loop.length == 0) {
        return find(intro, Math.min(time, introLength - 1));
      }
      return find(loop, (time - introLength) % loopLength);
    }

    private static Located find(Step[] steps, long time) {
      long start = 0;
      for (Step step : steps) {
        if (time < start + step.ms) {
          return new Located(step, time - start);
        }
        start += step.ms;
      }
      Step last = steps[steps.length - 1];
      return new Located(last, last.ms);
    }

    private static long length(Step[] steps) {
      long sum = 0;
      for (Step step : steps) {
        sum += step.ms;
      }
      return sum;
    }
  }

  private record Located(Step step, long offset) {}
}
