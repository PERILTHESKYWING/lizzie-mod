package featurecat.lizzie.gui;

import featurecat.lizzie.gui.ClawdMotion.Act;
import featurecat.lizzie.gui.ClawdMotion.Mood;
import featurecat.lizzie.gui.ClawdSprite.Eyes;
import featurecat.lizzie.gui.ClawdSprite.Pose;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.LongSupplier;
import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * Clawd, a small orange buddy that peeks over the AI Coach buttons and reacts to the game: it waves
 * hello, watches the board while the AI thinks, squints happily at a good move, hops at a brilliant
 * one, startles at a blunder, points at the board with a hint open and celebrates a win. Click it
 * to say hi; the × that shows on hover turns it off (the coach setup turns it back on).
 *
 * <p>It is cheap: one single-shot timer wakes it only when its pose changes, which is seconds apart
 * while it rests; hops run at about 60 frames a second for under a second and repaint only this
 * small component. It stops while no game runs or it is turned off.
 */
final class CoachClawd extends JComponent {
  /** Cells left of the art for its signs, and right of it for a raised arm. */
  private static final int LEFT_CELLS = 9;

  private static final int RIGHT_CELLS = 3;
  static final int WIDTH = (LEFT_CELLS + ClawdSprite.COLUMNS + RIGHT_CELLS) * ClawdSprite.UNIT;

  /** Where the art ends, from the component's left edge. */
  static final int ART_RIGHT = (LEFT_CELLS + ClawdSprite.COLUMNS) * ClawdSprite.UNIT;

  /** How far the art (the tip of its right arm) stays from the right edge of the buttons. */
  static final int ART_INSET = 0;

  /** The art at rest plus room above for hops and signs, which reach at most 15 px higher. */
  static final int HEIGHT = ClawdSprite.ROWS * ClawdSprite.UNIT + ClawdMotion.HEADROOM;

  private static final int CLOSE_RADIUS = 7;
  private static final Color CLOSE_FILL = new Color(0x2a, 0x30, 0x33);
  private static final Color CLOSE_RING = new Color(0x4a, 0x52, 0x55);

  private final ClawdSetting setting;
  private final Runnable onShownChanged;
  private final LongSupplier clock;
  private final double scale;
  private final boolean closable;
  private boolean signs = true;
  private final Timer timer;
  private boolean active;
  private Mood mood = Mood.IDLE;
  private long moodStart;
  private Act act;
  private long actStart;
  private Color markColor;
  private CoachPanelState last;
  private boolean hover;
  private boolean hoverClose;
  private Pose painted;

  /**
   * @param onShownChanged called when Clawd turns itself off, so the panel can give back its room
   */
  CoachClawd(ClawdSetting setting, Runnable onShownChanged) {
    this(setting, onShownChanged, System::currentTimeMillis);
  }

  CoachClawd(ClawdSetting setting, Runnable onShownChanged, LongSupplier clock) {
    this(setting, onShownChanged, clock, 1, true);
  }

  /**
   * @param scale how much larger than in the coach panel Clawd is drawn
   * @param closable whether the × on hover turns Clawd off; panels with their own switch say no
   */
  CoachClawd(
      ClawdSetting setting,
      Runnable onShownChanged,
      LongSupplier clock,
      double scale,
      boolean closable) {
    this.setting = setting;
    this.onShownChanged = onShownChanged;
    this.clock = clock;
    this.scale = scale;
    this.closable = closable;
    timer = new Timer(0, event -> tick());
    timer.setRepeats(false);
    setOpaque(false);
    setFocusable(false);
    setVisible(false);
    setToolTipText(text("CoachClawd.tip", "Clawd cheers you on. Click to say hi."));
    MouseAdapter mouse =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            hovered(e.getX(), e.getY());
          }

          @Override
          public void mouseEntered(MouseEvent e) {
            hovered(e.getX(), e.getY());
          }

          @Override
          public void mouseExited(MouseEvent e) {
            hovered(-1, -1);
          }

          @Override
          public void mouseClicked(MouseEvent e) {
            clicked(e.getX(), e.getY());
          }
        };
    addMouseListener(mouse);
    addMouseMotionListener(mouse);
  }

  /** The component's width at its scale. */
  int scaledWidth() {
    return (int) Math.round(WIDTH * scale);
  }

  /** The component's height at its scale. */
  int scaledHeight() {
    return (int) Math.round(HEIGHT * scale);
  }

  /** Where the art starts, from the component's left edge, at its scale. */
  int scaledArtLeft() {
    return (int) Math.round(LEFT_CELLS * ClawdSprite.UNIT * scale);
  }

  /** Where the art ends, from the component's left edge, at its scale. */
  int scaledArtRight() {
    return (int) Math.round(ART_RIGHT * scale);
  }

  /** Whether Clawd takes its room in the panel: a game runs and it is on or still waving bye. */
  boolean wanted() {
    return active && (setting.isOn() || act == Act.BYE);
  }

  /** A game started; Clawd waves hello with the first state. */
  void start() {
    active = true;
    last = null;
    act = null;
  }

  void stop() {
    active = false;
    last = null;
    act = null;
    hover = false;
    hoverClose = false;
    timer.stop();
  }

  /** Follows the panel's state; called on the event thread whenever the panel refreshes. */
  void update(CoachPanelState state) {
    if (!active) {
      return;
    }
    Act reaction = ClawdMotion.reaction(last, state);
    last = state;
    show(ClawdMotion.mood(state), reaction, markColor(state));
  }

  /**
   * Takes {@code next} as the mood and plays {@code reaction} when given; for panels other than the
   * coach, which work out Clawd's mood themselves. Called on the event thread.
   *
   * @param mark the colour of a question or exclamation mark in the reaction, or null
   */
  void show(Mood next, Act reaction, Color mark) {
    if (!active) {
      return;
    }
    long now = clock.getAsLong();
    if (next != mood) {
      mood = next;
      moodStart = now;
    }
    if (reaction != null && setting.isOn()) {
      play(reaction, mark, now);
    }
    schedule(now);
  }

  Mood mood() {
    return mood;
  }

  /** The reaction playing now, or null. */
  Act act() {
    long now = clock.getAsLong();
    return act != null && now - actStart < ClawdMotion.duration(act) ? act : null;
  }

  /** The pose Clawd has now. */
  Pose pose() {
    return pose(clock.getAsLong());
  }

  /** The art's bounds at rest, where clicks and hovers count. */
  Rectangle body() {
    double cell = ClawdSprite.UNIT * scale;
    int visible = (int) Math.round(ClawdSprite.ROWS * cell);
    return new Rectangle(
        (int) Math.round(LEFT_CELLS * cell),
        getHeight() - visible,
        (int) Math.round(ClawdSprite.COLUMNS * cell),
        visible);
  }

  /** The × that turns Clawd off, on the top right corner of its body. */
  Rectangle closeButton() {
    Rectangle body = body();
    int cx = body.x + body.width - ClawdSprite.UNIT;
    int cy = body.y - 2;
    return new Rectangle(
        cx - CLOSE_RADIUS, cy - CLOSE_RADIUS, 2 * CLOSE_RADIUS + 1, 2 * CLOSE_RADIUS + 1);
  }

  /** Turns Clawd off: it waves bye and ducks away, then the panel gives back its room. */
  void turnOff() {
    setting.setOn(false);
    hover = false;
    hoverClose = false;
    play(Act.BYE, null, clock.getAsLong());
    schedule(clock.getAsLong());
  }

  /** Starts the animation as soon as the panel lays Clawd out. */
  @Override
  public void setVisible(boolean visible) {
    boolean changed = visible != isVisible();
    super.setVisible(visible);
    if (changed && visible && timer != null) {
      schedule(clock.getAsLong());
    }
  }

  /** Only the art and its × take the mouse; the empty room around them stays the panel's. */
  @Override
  public boolean contains(int x, int y) {
    return wanted()
        && act != Act.BYE
        && (body().contains(x, y) || (closable && hover && closeButton().contains(x, y)));
  }

  @Override
  public String getToolTipText(MouseEvent event) {
    return closable && hover && closeButton().contains(event.getPoint())
        ? text(
            "CoachClawd.hide",
            "Hide Clawd (turn it back on under More settings in the coach setup)")
        : super.getToolTipText(event);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      Pose pose = pose(clock.getAsLong());
      painted = pose;
      Graphics2D art = (Graphics2D) g.create();
      try {
        art.scale(scale, scale);
        ClawdSprite.paint(
            art,
            LEFT_CELLS * ClawdSprite.UNIT,
            (int) Math.round(getHeight() / scale),
            ClawdSprite.UNIT,
            pose);
      } finally {
        art.dispose();
      }
      if (closable && hover && act() == null) {
        paintClose(g);
      }
    } finally {
      g.dispose();
    }
  }

  private void paintClose(Graphics2D g) {
    CoachPaint.smooth(g);
    Rectangle close = closeButton();
    g.setColor(hoverClose ? CoachPanel.RAISED.brighter() : CLOSE_FILL);
    g.fillOval(close.x, close.y, close.width - 1, close.height - 1);
    g.setColor(CLOSE_RING);
    g.drawOval(close.x, close.y, close.width - 1, close.height - 1);
    g.setColor(hoverClose ? CoachPanel.TEXT : CoachPanel.MUTED);
    g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    int cx = close.x + close.width / 2;
    int cy = close.y + close.height / 2;
    g.drawLine(cx - 3, cy - 3, cx + 3, cy + 3);
    g.drawLine(cx - 3, cy + 3, cx + 3, cy - 3);
  }

  Pose pose(long now) {
    Pose pose;
    if (act != null && now - actStart < ClawdMotion.duration(act)) {
      pose = ClawdMotion.pose(act, now - actStart, markColor);
    } else {
      pose = ClawdMotion.pose(mood, now - moodStart);
      if (hover && pose.eyes() != Eyes.CLOSED && pose.eyes() != Eyes.HAPPY) {
        // Looks up at the pointer.
        pose = pose.eyes(Eyes.UP);
      }
    }
    return signs ? pose : pose.mark(ClawdSprite.Mark.NONE);
  }

  /** Whether Clawd shows signs (hearts, dots, marks) beside his head; panels may turn them off. */
  boolean showsSigns() {
    return signs;
  }

  void showSigns(boolean value) {
    signs = value;
    repaint();
  }

  private void play(Act next, Color color, long now) {
    if (act != null && now - actStart < ClawdMotion.duration(act) && rank(next) < rank(act)) {
      return;
    }
    act = next;
    actStart = now;
    markColor = color;
  }

  /** A reaction only cuts off one that matters as much or less; nothing cuts off the goodbye. */
  private static int rank(Act act) {
    switch (act) {
      case BYE:
        return 5;
      case WIN:
      case CHEER_UP:
      case OOPS:
        return 4;
      case STAR:
      case HMM:
        return 3;
      case HELLO:
        return 2;
      case PET:
      case NOD:
      default:
        return 1;
    }
  }

  /** One timer wake-up: ends a finished reaction, repaints when the pose changed, sleeps again. */
  void tick() {
    long now = clock.getAsLong();
    if (act != null && now - actStart >= ClawdMotion.duration(act)) {
      Act ended = act;
      act = null;
      if (ended == Act.BYE) {
        timer.stop();
        onShownChanged.run();
        return;
      }
    }
    if (!pose(now).equals(painted)) {
      repaint();
    }
    schedule(now);
  }

  /** Wakes up for the next change of pose only; sleeps while hidden or turned off. */
  private void schedule(long now) {
    if (!wanted() || !isShowing()) {
      timer.stop();
      return;
    }
    long delay;
    if (act != null && now - actStart < ClawdMotion.duration(act)) {
      long elapsed = now - actStart;
      delay = Math.min(ClawdMotion.next(act, elapsed), ClawdMotion.duration(act) - elapsed);
    } else {
      delay = ClawdMotion.next(mood, now - moodStart);
    }
    timer.setInitialDelay((int) Math.max(1, Math.min(60_000, delay)));
    timer.restart();
  }

  private void hovered(int x, int y) {
    boolean onBody = body().contains(x, y);
    boolean onClose = closable && (hover || onBody) && closeButton().contains(x, y);
    boolean now = onBody || onClose;
    if (now && !hover && mood == Mood.IDLE) {
      long time = clock.getAsLong();
      if (time - moodStart >= ClawdMotion.SLEEP_AFTER) {
        moodStart = time; // wakes up
      }
    }
    if (now != hover || onClose != hoverClose) {
      hover = now;
      hoverClose = onClose;
      setCursor(
          java.awt.Cursor.getPredefinedCursor(
              now ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
      repaint();
    }
  }

  private void clicked(int x, int y) {
    if (!wanted() || act == Act.BYE) {
      return;
    }
    if (closable && hover && closeButton().contains(x, y)) {
      turnOff();
    } else if (body().contains(x, y)) {
      long now = clock.getAsLong();
      play(Act.PET, null, now);
      schedule(now);
      repaint();
    }
  }

  /** The colour of a question or exclamation mark: the rating's colour. */
  private static Color markColor(CoachPanelState state) {
    if (state.prompt() != null && state.prompt().warm() && state.prompt().verdict() != null) {
      return CoachPaint.verdictColor(state.prompt().verdict());
    }
    if (state.moveCard() != null && state.moveCard().verdict() != null) {
      return CoachPaint.verdictColor(state.moveCard().verdict());
    }
    return CoachPanel.WARNING;
  }

  private static String text(String key, String fallback) {
    return CoachPanel.text(key, fallback);
  }
}
