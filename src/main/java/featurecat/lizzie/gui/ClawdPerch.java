package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.analysis.AutomaticQuickAnalysisTask;
import featurecat.lizzie.gui.PerchMotion.Act;
import featurecat.lizzie.gui.PerchMotion.Clip;
import featurecat.lizzie.gui.PerchMotion.Frame;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.Random;
import java.util.ResourceBundle;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Clawd's home in the main window: he stands on the toolbar's bottom edge, in the free stretch at
 * the right of the menu strip and the toolbar, and watches the game. When a move appears on the
 * board he looks down at it; he startles at a blunder, cheers the only good move, holds up taken
 * stones, shrugs at a pass, bows at the end of a game and stamps a seal when the whole game has
 * been analysed. While the player is away he has tea, reads a scroll, does tai chi or floats on a
 * cloud, and after a long while he dozes off. Click him to say hi; right-click to hide him (View →
 * Appearance shows him again).
 *
 * <p>Moves are judged only once the stepping stops ({@link #SETTLE_MS}) and only one move forward,
 * so holding an arrow key or jumping around the game never sets him off. One single-shot timer
 * wakes him only when his pose changes.
 */
final class ClawdPerch extends JComponent {
  static final String KEY = "perch-clawd";
  static final long SETTLE_MS = 350;
  static final long ANALYSIS_WAIT_MS = 2500;
  static final long PASTIME_AFTER = 20_000;
  static final long PASTIME_GAP = 40_000;
  static final long SLEEP_AFTER = 240_000;

  /** A big reaction this soon after the last one is only a glance, so stepping never nags. */
  static final long REACTION_GAP = 3000;

  private static final int UNIT = ClawdSprite.UNIT;

  /** Cells kept free left of the art for its signs, and right of it for what he holds. */
  static final int LEFT_CELLS = 8;

  static final int RIGHT_CELLS = 6;

  /** The narrowest stretch the perch takes: Clawd, his signs and room for a few steps. */
  static final int MIN_WIDTH = (LEFT_CELLS + ClawdSprite.COLUMNS + RIGHT_CELLS + 12) * UNIT;

  /** Clawd at rest plus room above for hops, a raised stamp and a tossed stone. */
  static final int MIN_HEIGHT = ClawdSprite.ROWS * UNIT + 16;

  private static final Logger LOG = LoggerFactory.getLogger(ClawdPerch.class);

  private final Supplier<BoardHistoryList> history;
  private final Supplier<Config> config;
  private final LongSupplier clock;
  private final Random random;
  private final Timer timer;
  private final Timer settle;
  private final Timer retry;
  private Component[] strips = new Component[0];

  private Clip clip;
  private long clipStart;
  private Act act;
  private boolean sleeping;
  private int x = -1;
  private Object root;
  private BoardHistoryNode seen;
  private BoardHistoryNode settled;

  /** Whether {@link #settled} had no next move while the board showed it. */
  private boolean settledWasTip;

  /** The first move played on past the end of a record that has its result; see PerchWatch. */
  private BoardHistoryNode playedOn;

  private BoardHistoryNode pending;
  private long pendingSince;
  private long lastActivity;
  private long nextPastime;
  private Act lastPastime;
  private long lastPlaced;
  private boolean hidden;
  private long lastReaction = Long.MIN_VALUE / 2;

  ClawdPerch(Supplier<BoardHistoryList> history, Supplier<Config> config) {
    this(history, config, System::currentTimeMillis, new Random());
  }

  ClawdPerch(
      Supplier<BoardHistoryList> history,
      Supplier<Config> config,
      LongSupplier clock,
      Random random) {
    this.history = history;
    this.config = config;
    this.clock = clock;
    this.random = random;
    timer = new Timer(0, e -> tick());
    timer.setRepeats(false);
    settle = new Timer((int) SETTLE_MS, e -> settled());
    settle.setRepeats(false);
    retry = new Timer((int) ANALYSIS_WAIT_MS, e -> judge());
    retry.setRepeats(false);
    setOpaque(false);
    setFocusable(false);
    setVisible(false);
    setToolTipText(text("ClawdPerch.tip", "Clawd watches your game. Click to say hi."));
    MouseAdapter mouse =
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent e) {
            if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) {
              showMenu(e);
            } else if (SwingUtilities.isLeftMouseButton(e)) {
              activity();
              play(Act.PET, null);
            }
          }

          @Override
          public void mouseReleased(MouseEvent e) {
            if (e.isPopupTrigger()) {
              showMenu(e);
            }
          }
        };
    addMouseListener(mouse);
  }

  /**
   * Adds the perch to {@code base} above the strips and keeps it in the free stretch of {@code
   * strips} (the menu strip and the toolbar).
   */
  static ClawdPerch install(
      JLayeredPane base,
      Supplier<BoardHistoryList> history,
      Supplier<Config> config,
      Component... strips) {
    ClawdPerch perch = new ClawdPerch(history, config);
    perch.strips = strips;
    base.add(perch, Integer.valueOf(5));
    ComponentAdapter relayout =
        new ComponentAdapter() {
          @Override
          public void componentResized(ComponentEvent e) {
            perch.place();
          }

          @Override
          public void componentMoved(ComponentEvent e) {
            perch.place();
          }

          @Override
          public void componentShown(ComponentEvent e) {
            perch.place();
          }

          @Override
          public void componentHidden(ComponentEvent e) {
            perch.place();
          }
        };
    base.addComponentListener(relayout);
    for (Component strip : strips) {
      if (strip != null) {
        strip.addComponentListener(relayout);
      }
    }
    return perch;
  }

  /**
   * Adds the switch for the perch to {@code menu}; it finds the perch of the window the menu
   * belongs to when it opens. The menu bar ({@code owner}) is not in the window when the menus open
   * from the window's own menu strip, so the menu's popup chain is followed first.
   */
  static void addMenuItem(JMenu menu, ResourceBundle bundle, JComponent owner) {
    JFontCheckBoxMenuItem item = new JFontCheckBoxMenuItem(bundle.getString("Menu.perchClawd"));
    item.addActionListener(
        e -> {
          ClawdPerch perch = ofAny(menu, owner);
          if (perch != null) {
            perch.setShown(item.isSelected());
          }
        });
    menu.addMenuListener(
        new MenuListener() {
          @Override
          public void menuSelected(MenuEvent e) {
            ClawdPerch perch = ofAny(menu, owner);
            item.setEnabled(perch != null);
            item.setSelected(perch != null && perch.isOn());
          }

          @Override
          public void menuDeselected(MenuEvent e) {}

          @Override
          public void menuCanceled(MenuEvent e) {}
        });
    menu.add(item);
  }

  /** The perch of the window the first of {@code components} that has one is in, or null. */
  static ClawdPerch ofAny(Component... components) {
    for (Component component : components) {
      ClawdPerch perch = of(component);
      if (perch != null) {
        return perch;
      }
    }
    return null;
  }

  /**
   * The perch of the window {@code component} is in, or null. A popup menu leads to the component
   * that showed it (a heavyweight popup has a root pane of its own, without a perch).
   */
  static ClawdPerch of(Component component) {
    for (Component at = component; at != null; ) {
      if (at instanceof JRootPane) {
        Object perch = ((JRootPane) at).getClientProperty(ClawdPerch.class);
        if (perch instanceof ClawdPerch) {
          return (ClawdPerch) perch;
        }
      }
      at = at instanceof JPopupMenu ? ((JPopupMenu) at).getInvoker() : at.getParent();
    }
    return null;
  }

  @Override
  public void addNotify() {
    super.addNotify();
    JRootPane rootPane = getRootPane();
    if (rootPane != null) {
      rootPane.putClientProperty(ClawdPerch.class, this);
    }
  }

  /** Whether the player wants Clawd on the perch. */
  boolean isOn() {
    Config current = config.get();
    return current == null || current.uiConfig == null
        ? !hidden
        : current.uiConfig.optBoolean(KEY, true);
  }

  void setShown(boolean on) {
    hidden = !on;
    Config current = config.get();
    if (current != null
        && current.uiConfig != null
        && current.uiConfig.optBoolean(KEY, true) != on) {
      current.uiConfig.put(KEY, on);
      try {
        current.save();
      } catch (IOException | RuntimeException failure) {
        LOG.warn("Failed to save whether Clawd shows in the main window", failure);
      }
    }
    if (on) {
      root = null; // greet again on the next look
      place();
      look();
    } else {
      stop();
    }
  }

  /**
   * Looks at the board: called whenever the main window refreshes. Cheap when nothing changed; a
   * new game makes Clawd walk in, a new position is judged once the stepping settles.
   */
  void look() {
    if (!isOn()) {
      stop();
      return;
    }
    BoardHistoryList game = history.get();
    if (game == null) {
      return;
    }
    long now = clock.getAsLong();
    if (now - lastPlaced > 1000 || !isVisible()) {
      place();
    }
    if (!isVisible()) {
      return;
    }
    BoardHistoryNode node = game.getCurrentHistoryNode();
    Object start = game.getStart();
    if (start != root) {
      root = start;
      seen = node;
      settled = node;
      settledWasTip = node.next().isEmpty();
      playedOn = null;
      pending = null;
      activity();
      play(Act.ARRIVE, null);
      return;
    }
    if (node == settled) {
      settledWasTip = node.next().isEmpty(); // a record may still be loading into this game
    }
    if (node != seen) {
      seen = node;
      activity();
      settle.restart();
    } else if (pending != null && pending == node) {
      judge();
    }
  }

  /** Quick analysis of the game ended: the seal only when it ended with every move analysed. */
  void analysed(AutomaticQuickAnalysisTask.EndReason reason) {
    if (reason == AutomaticQuickAnalysisTask.EndReason.COMPLETED && isVisible() && isOn()) {
      activity();
      play(Act.ANALYSED, null);
    }
  }

  /** The stepping stopped: a single move forward is judged. */
  void settled() {
    BoardHistoryNode node = seen;
    BoardHistoryNode before = settled;
    boolean beforeWasTip = settledWasTip;
    settled = node;
    settledWasTip = node != null && node.next().isEmpty();
    pending = null;
    if (node == null || before == null || node.previous().orElse(null) != before) {
      return;
    }
    if (beforeWasTip && playedOn == null && !result(history.get()).isBlank()) {
      playedOn = node; // played on from the end of a finished game: no longer its end
    }
    pending = node;
    pendingSince = clock.getAsLong();
    judge();
  }

  private void judge() {
    BoardHistoryNode node = pending;
    BoardHistoryList game = history.get();
    if (node == null || game == null || node != seen) {
      pending = null;
      return;
    }
    PerchWatch.Facts facts = PerchWatch.facts(node, result(game), playedOn);
    if (facts == null) {
      pending = null;
      return;
    }
    PerchWatch.Event event = PerchWatch.judge(facts);
    long waited = clock.getAsLong() - pendingSince;
    boolean couldBeMore = event == PerchWatch.Event.MOVE || event == PerchWatch.Event.CAPTURE;
    if (!facts.judged() && couldBeMore && waited < ANALYSIS_WAIT_MS) {
      // The analysis of the new position may still come: judge again when it does (see look)
      // or when the wait is over.
      retry.setInitialDelay((int) Math.max(1, ANALYSIS_WAIT_MS - waited));
      retry.restart();
      return;
    }
    pending = null;
    retry.stop();
    react(event, facts);
  }

  private static String result(BoardHistoryList game) {
    String result =
        game == null || game.getGameInfo() == null ? "" : game.getGameInfo().getResult();
    return result == null ? "" : result;
  }

  void react(PerchWatch.Event event, PerchWatch.Facts facts) {
    long now = clock.getAsLong();
    boolean big = event != PerchWatch.Event.MOVE && event != PerchWatch.Event.GAME_END;
    if (big && now - lastReaction < REACTION_GAP) {
      event = PerchWatch.Event.MOVE;
    } else if (big) {
      lastReaction = now;
    }
    switch (event) {
      case GAME_END:
        play(Act.GAME_END, facts.blackWon());
        break;
      case PASS:
        play(Act.PASS, null);
        break;
      case BLUNDER:
        play(Act.BLUNDER, null);
        break;
      case CAPTURE:
        play(Act.CAPTURE, !facts.blackMoved());
        break;
      case GREAT:
        play(Act.GREAT, null);
        break;
      case MOVE:
      default:
        if (act == null || act.pastime()) {
          play(Act.GLANCE, null);
        }
        break;
    }
  }

  /** What Clawd is doing now; null while he rests. */
  Act act() {
    return act;
  }

  boolean sleeping() {
    return sleeping;
  }

  /** Where Clawd's grid starts, in logical pixels from the perch's left edge. */
  int standing() {
    return clip == null ? x : clip.at(clock.getAsLong() - clipStart).x();
  }

  /** Where Clawd lives: near the right end of the perch, clear of the toolbar's last button. */
  int home() {
    return Math.max(LEFT_CELLS * UNIT, getWidth() - (ClawdSprite.COLUMNS + RIGHT_CELLS) * UNIT);
  }

  private int leftmost() {
    return LEFT_CELLS * UNIT;
  }

  void play(Act next, Boolean blackStone) {
    if (!isVisible()) {
      return;
    }
    long now = clock.getAsLong();
    int from = clamp(standing() < 0 ? home() : standing());
    int to = from;
    if (next == Act.ARRIVE) {
      from = home();
      to = from;
    } else if (next == Act.STROLL) {
      to = strollTarget(from);
    }
    if (next == Act.JUGGLE && blackStone == null) {
      blackStone = random.nextBoolean();
    }
    act = next;
    sleeping = false;
    clip = PerchMotion.clip(next, from, to, blackStone);
    clipStart = now;
    repaint();
    schedule(0);
  }

  private int strollTarget(int from) {
    int home = home();
    if (from != home) {
      return home; // back home after a stroll
    }
    int room = home - leftmost();
    int distance = Math.min(room, (4 + random.nextInt(8)) * PerchMotion.STEP);
    return home - distance;
  }

  private int clamp(int value) {
    int max = home();
    return Math.max(Math.min(leftmost(), max), Math.min(value, max));
  }

  private void activity() {
    long now = clock.getAsLong();
    lastActivity = now;
    nextPastime = Math.max(nextPastime, now + PASTIME_AFTER);
    if (sleeping) {
      sleeping = false;
      play(Act.WAKE, null);
    }
  }

  private void tick() {
    if (!isVisible() || clip == null) {
      return;
    }
    long now = clock.getAsLong();
    long t = now - clipStart;
    if (act != null && clip.done(t)) {
      x = clamp(clip.endX());
      if (act.pastime()) {
        nextPastime = now + PASTIME_GAP + random.nextInt(50_000);
      }
      act = null;
      clip = PerchMotion.rest(x);
      clipStart = now;
      t = 0;
    }
    if (act == null) {
      long idle = now - lastActivity;
      if (!sleeping && idle >= SLEEP_AFTER) {
        sleeping = true;
        x = clip.at(t).x();
        clip = PerchMotion.sleep(x);
        clipStart = now;
        t = 0;
      } else if (!sleeping && idle >= PASTIME_AFTER && now >= nextPastime) {
        play(pickPastime(), null);
        return;
      }
    }
    repaint();
    long wait = clip.next(t);
    if (act == null && !sleeping) {
      long untilPastime = Math.max(1, Math.max(nextPastime, lastActivity + PASTIME_AFTER) - now);
      long untilSleep = Math.max(1, lastActivity + SLEEP_AFTER - now);
      wait = Math.min(wait, Math.min(untilPastime, untilSleep));
    }
    schedule(wait);
  }

  /** A pastime unlike the last one; now and then a stroll instead (or home again after one). */
  Act pickPastime() {
    int standing = clamp(standing());
    if (standing != home() || random.nextInt(4) == 0) {
      lastPastime = Act.STROLL;
      return Act.STROLL;
    }
    Act pick;
    do {
      pick = PerchMotion.PASTIMES.get(random.nextInt(PerchMotion.PASTIMES.size()));
    } while (pick == lastPastime);
    lastPastime = pick;
    return pick;
  }

  private void schedule(long wait) {
    if (wait == Long.MAX_VALUE) {
      return;
    }
    timer.stop();
    timer.setInitialDelay((int) Math.max(1, Math.min(Integer.MAX_VALUE, wait)));
    timer.start();
  }

  private void stop() {
    timer.stop();
    settle.stop();
    retry.stop();
    if (isVisible()) {
      setVisible(false);
    }
  }

  /** Moves the perch into the free stretch of the strips, or hides it when there is none. */
  void place() {
    lastPlaced = clock.getAsLong();
    java.awt.Container base = getParent();
    if (base == null) {
      return;
    }
    Rectangle free = isOn() ? PerchSpace.free(base, MIN_WIDTH, strips) : null;
    if (free == null || free.height < MIN_HEIGHT) {
      stop();
      return;
    }
    if (!free.equals(getBounds())) {
      int fromRight = getWidth() - standing();
      setBounds(free);
      if (x >= 0) {
        int was = standing();
        x = clamp(getWidth() - fromRight);
        if (act != null && clip != null) {
          clip = clip.shifted(x - was); // the act plays on at his new place
        } else if (clip != null) {
          clip = sleeping ? PerchMotion.sleep(x) : PerchMotion.rest(x);
          clipStart = clock.getAsLong();
        }
      }
    }
    if (!isVisible()) {
      setVisible(true);
      if (clip == null) {
        x = home();
        clip = PerchMotion.rest(x);
        clipStart = clock.getAsLong();
      }
      schedule(0);
    }
  }

  @Override
  public boolean contains(int px, int py) {
    if (clip == null) {
      return false;
    }
    Frame frame = clip.at(clock.getAsLong() - clipStart);
    int left = frame.x() + 2 * UNIT;
    int floor = floor();
    int top = floor - ClawdSprite.ROWS * UNIT - Math.max(0, frame.pose().lift());
    return px >= left && px < left + 12 * UNIT && py >= top && py < floor;
  }

  /** His feet rest on the toolbar's bottom border, the perch's last row. */
  private int floor() {
    return getHeight();
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (clip == null) {
      return;
    }
    Frame frame = clip.at(clock.getAsLong() - clipStart);
    Graphics2D g = (Graphics2D) graphics;
    ClawdSprite.paint(g, frame.x(), floor(), UNIT, frame.pose());
    ClawdKit.paint(g, frame.x(), floor(), UNIT, frame.pose(), frame.kit(), frame.rise());
  }

  private void showMenu(MouseEvent e) {
    JPopupMenu popup = new JPopupMenu();
    JMenuItem hide = new JMenuItem(text("ClawdPerch.hide", "Hide Clawd"));
    hide.addActionListener(event -> setShown(false));
    popup.add(hide);
    popup.show(this, e.getX(), e.getY());
  }

  private static String text(String key, String fallback) {
    try {
      return featurecat.lizzie.Lizzie.resourceBundle.getString(key);
    } catch (RuntimeException e) {
      return fallback;
    }
  }
}
