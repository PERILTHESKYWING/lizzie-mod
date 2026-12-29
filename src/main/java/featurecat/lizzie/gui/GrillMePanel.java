package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.gui.ClawdMotion.Act;
import featurecat.lizzie.training.GrillGrade;
import featurecat.lizzie.training.GrillPicker;
import featurecat.lizzie.training.GrillPuzzle;
import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Random;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Grill Me, docked right of the board while reviewing a game: pick whose blunders to try, then for
 * each one find a better move than the game's. It is set before green hills in morning mist, with
 * flat dark cards and big numbers; Clawd hosts from the header and pops up on the board after each
 * answer. Its buttons never take keyboard focus, so the board keeps its shortcuts.
 */
public final class GrillMePanel extends JPanel {
  static final int WIDTH = 360;
  static final int PAD = 18;

  /** Between a card's edge and its words. */
  private static final int CARD_PAD = 18;

  private static final int CHIPS = 4;
  private static final long POP_MILLIS = 460;
  private static final long RISE_MILLIS = 260;
  private static final long COUNT_MILLIS = 700;
  private static final long SLIDE_MILLIS = 280;
  private static final long ENSO_MILLIS = 900;
  private static final long STAR_MILLIS = 1000;
  private static final long FILL_MILLIS = 420;

  /** The header's bottom: Clawd stands on it. */
  private static final int HEADER = 72;

  /** The row of segments under it, down to the header band's lower edge. */
  private static final int PROGRESS_HEIGHT = 28;

  private static final int SETTINGS_TOP = HEADER + 70;

  private static final int ICON_BUTTON = 36;

  /**
   * How tall the parts are: a laptop's window leaves the panel less than the 770 px that a verdict
   * with all its buttons takes, and what lies below its edge cannot be pressed.
   *
   * @param stats the card with the points, the streak and the solved puzzles
   * @param button the main button; the pair under it and the quiet row are lower
   */
  record Sizes(
      int gap, int stats, int prompt, int row, int bonus, int tile, int choice, int button) {
    static final Sizes ROOMY = new Sizes(14, 66, 112, 38, 32, 58, 80, 58);
    static final Sizes TIGHT = new Sizes(8, 46, 88, 30, 28, 36, 58, 44);

    /** Without the points, which the summary shows. */
    static final Sizes TINY = new Sizes(8, 0, 88, 30, 28, 36, 56, 44);

    static Sizes of(int height) {
      return height <= 0 || height >= 770 ? ROOMY : height >= 605 ? TIGHT : TINY;
    }

    boolean roomy() {
      return this == ROOMY;
    }

    int below(int roomy, int tight) {
      return roomy() ? roomy : tight;
    }
  }

  private static final double CLAWD_SCALE = 1.35;

  private final GrillMeController controller;
  private final LongSupplier clock;
  private final GrillMeSettings settings;
  private final GrillQuips quips;
  private final GrillPopup popup;
  private final JButton closeButton = new IconButton(IconButton.Icon.CLOSE);
  private final JButton gearButton = new IconButton(IconButton.Icon.GEAR);
  private final GrillChoiceCard blackCard = new GrillChoiceCard(GrillChoiceCard.Stones.BLACK);
  private final GrillChoiceCard whiteCard = new GrillChoiceCard(GrillChoiceCard.Stones.WHITE);
  private final GrillChoiceCard bothCard = new GrillChoiceCard(GrillChoiceCard.Stones.BOTH);
  private final GrillButton analyseButton = GrillButton.primary();
  private final GrillButton primaryButton = GrillButton.primary();
  private final GrillButton leftButton = GrillButton.secondary();
  private final GrillButton rightButton = GrillButton.secondary();
  private final GrillButton quietButton = GrillButton.ghost();
  private final GrillButton backButton = GrillButton.accent();
  private final GrillButton endButton = GrillButton.ghost();
  private final GrillButton doneButton = GrillButton.primary();
  private final GrillToggle hintsToggle;
  private final GrillToggle clawdToggle;
  private final GrillToggle popupsToggle;
  private final GrillToggle roastToggle;
  private final CoachClawd clawd;
  private final Timer tickTimer;
  private final Timer animationTimer;
  private final Random random = new Random(7);

  private Runnable primaryAction = () -> {};
  private Runnable leftAction = () -> {};
  private Runnable rightAction = () -> {};
  private Runnable quietAction = () -> {};
  private String signature = "";
  private long lastSetupRefresh;
  private List<GrillPuzzle> blunders = List.of();
  private boolean analysed;
  private boolean analysing;
  private boolean settingsOpen;
  private int shownScore;
  private int scoreFrom;
  private int scoreTo;
  private long scoreAt = -1;
  private long popAt = -1;
  private long slideAt = -1;
  private long ensoAt = -1;
  private long starsAt = -1;
  private long streakAt = -1;
  private long fillAt = -1;
  private int fillIndex = -1;
  private int seenStreak;
  private int seenFightMove = 1;
  private boolean seenFightWon;

  /** A pop-up that waits for the one on the board to finish, such as "Fight won!". */
  private Runnable queuedPopup;

  private GrillSession.Award seenAward;
  private boolean seenRevealed;
  private GrillClawdCues.Moment clawdMoment;
  private BufferedImage background;
  private GrillSession seenSession;
  private int seenIndex = -1;

  private Sizes sizes = Sizes.ROOMY;

  /** Section bounds from the last layout, shared by painting. */
  private int promptTop;

  private int statusTop;
  private int statusHeight;
  private int setupChoicesTop;
  private int summaryChipsTop;

  GrillMePanel(GrillMeController controller) {
    this(
        controller,
        System::currentTimeMillis,
        new GrillMeSettings(() -> null),
        new GrillQuips(kind -> null, new Random(3)),
        () -> null,
        () -> null);
  }

  GrillMePanel(
      GrillMeController controller,
      LongSupplier clock,
      GrillMeSettings settings,
      GrillQuips quips,
      Supplier<Rectangle> boardArea,
      Supplier<GrillPopup.Grid> boardGrid) {
    super(null);
    this.controller = controller;
    this.clock = clock;
    this.settings = settings;
    this.quips = quips;
    popup = new GrillPopup(clock, boardArea, boardGrid);
    clawd = new CoachClawd(settings.clawd(), this::clawdTurnedOff, clock, CLAWD_SCALE, false);
    clawd.showSigns(false);
    hintsToggle = toggle(GrillMeSettings.Option.HINTS);
    clawdToggle = toggle(GrillMeSettings.Option.CLAWD);
    popupsToggle = toggle(GrillMeSettings.Option.POPUPS);
    roastToggle = toggle(GrillMeSettings.Option.ROAST);
    controller.setHints(settings.hints());
    setOpaque(true);
    setBackground(GrillMeStyle.BACKGROUND);
    setVisible(false);
    tickTimer = new Timer(100, event -> tick());
    animationTimer = new Timer(16, event -> animate());
    closeButton.addActionListener(event -> act(this::closeOrLeaveSettings));
    gearButton.addActionListener(event -> act(() -> settingsOpen = !settingsOpen));
    doneButton.addActionListener(event -> act(() -> settingsOpen = false));
    blackCard.addActionListener(event -> act(() -> controller.start(GrillPicker.Side.BLACK)));
    whiteCard.addActionListener(event -> act(() -> controller.start(GrillPicker.Side.WHITE)));
    bothCard.addActionListener(event -> act(() -> controller.start(GrillPicker.Side.BOTH)));
    analyseButton.addActionListener(event -> act(controller::analyseGame));
    primaryButton.addActionListener(event -> act(() -> primaryAction.run()));
    leftButton.addActionListener(event -> act(() -> leftAction.run()));
    rightButton.addActionListener(event -> act(() -> rightAction.run()));
    quietButton.addActionListener(event -> act(() -> quietAction.run()));
    backButton.addActionListener(event -> act(controller::backToPuzzle));
    endButton.addActionListener(event -> act(controller::finish));
    for (JComponent component :
        new JComponent[] {
          closeButton,
          gearButton,
          blackCard,
          whiteCard,
          bothCard,
          analyseButton,
          primaryButton,
          leftButton,
          rightButton,
          quietButton,
          backButton,
          endButton,
          doneButton,
          hintsToggle,
          clawdToggle,
          popupsToggle,
          roastToggle
        }) {
      add(component);
    }
    add(clawd);
  }

  /** The panel of the main window. */
  static GrillMePanel live(
      LizzieFrame frame,
      Supplier<featurecat.lizzie.rules.Board> board,
      Supplier<featurecat.lizzie.analysis.Leelaz> engine,
      Supplier<featurecat.lizzie.Config> config) {
    GrillMeController controller =
        new GrillMeController(new LiveGrillMeHost(frame, board, engine, config));
    return new GrillMePanel(
        controller,
        System::currentTimeMillis,
        new GrillMeSettings(config),
        GrillQuips.live(),
        () -> liveBoardArea(frame.mainPanel),
        () -> liveGrid(frame.mainPanel, controller.marks().grid()));
  }

  /**
   * The main board's bounds in the window's layered pane, where the pop-up goes: the board panel
   * paints in device pixels, the pane works in logical ones.
   */
  private static Rectangle liveBoardArea(JComponent boardPanel) {
    BoardRenderer renderer = LizzieFrame.boardRenderer;
    if (renderer == null || boardPanel == null) {
      return null;
    }
    java.awt.Point at = renderer.getLocation();
    return new Rectangle(
        boardPanel.getX() + featurecat.lizzie.util.Utils.zoomIn(at.x),
        boardPanel.getY() + featurecat.lizzie.util.Utils.zoomIn(at.y),
        featurecat.lizzie.util.Utils.zoomIn(renderer.boardWidth),
        featurecat.lizzie.util.Utils.zoomIn(renderer.boardHeight));
  }

  /**
   * The board's grid in the layered pane, from where the marks were last painted: {left, top,
   * square} in the board panel's device pixels.
   */
  private static GrillPopup.Grid liveGrid(JComponent boardPanel, int[] grid) {
    if (grid == null || boardPanel == null) {
      return null;
    }
    return new GrillPopup.Grid(
        boardPanel.getX() + featurecat.lizzie.util.Utils.zoomIn(grid[0]),
        boardPanel.getY() + featurecat.lizzie.util.Utils.zoomIn(grid[1]),
        featurecat.lizzie.util.Utils.zoomIn(grid[2]));
  }

  GrillMeController controller() {
    return controller;
  }

  GrillPopup popup() {
    return popup;
  }

  GrillMeSettings settings() {
    return settings;
  }

  boolean settingsOpen() {
    return settingsOpen;
  }

  /** Opens Grill Me on the choice of player. */
  void open() {
    if (!controller.open()) {
      return;
    }
    refreshSetup(true);
    sync();
  }

  /** Starts a round on mistakes another tool picked, and shows it; false when there are none. */
  boolean start(List<GrillPuzzle> puzzles) {
    setVisible(true); // the window makes room for a panel that shows
    boolean started = controller.start(puzzles);
    sync();
    return started;
  }

  /**
   * A game or another record is about to take the board: a round ends before it does, and puts the
   * board and the analysis display back first, or the game would keep the round's.
   */
  static void makeWay(GrillMePanel panel) {
    if (panel != null && panel.ownsBoard() && SwingUtilities.isEventDispatchThread()) {
      panel.act(panel.controller::close);
    }
  }

  /** Whether a round runs, so clicks on the board are answers. */
  boolean ownsBoard() {
    return controller.ownsBoard();
  }

  /** A click on the board; true when Grill Me took it. */
  boolean boardClicked(int screenX, int screenY) {
    boolean taken = controller.boardClicked(screenX, screenY);
    if (taken) {
      sync();
    }
    return taken;
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(WIDTH, super.getPreferredSize().height);
  }

  private GrillToggle toggle(GrillMeSettings.Option option) {
    GrillToggle toggle = new GrillToggle(clock);
    toggle.set(settings.isOn(option), false);
    toggle.onChange(
        value -> {
          settings.set(option, value);
          if (option == GrillMeSettings.Option.HINTS) {
            controller.setHints(value);
          } else if (option == GrillMeSettings.Option.CLAWD) {
            clawd.setVisible(clawd.wanted());
          }
          sync();
        });
    return toggle;
  }

  private void closeOrLeaveSettings() {
    if (settingsOpen) {
      settingsOpen = false;
    } else {
      controller.close();
    }
  }

  private void act(Runnable action) {
    action.run();
    sync();
  }

  private void tick() {
    controller.tick();
    if (controller.phase() == GrillMeController.Phase.SETUP) {
      refreshSetup(false);
    }
    sync();
  }

  private void refreshSetup(boolean now) {
    long time = clock.getAsLong();
    if (!now && time - lastSetupRefresh < 1000) {
      return;
    }
    lastSetupRefresh = time;
    blunders = controller.blunders();
    analysed = controller.gameAnalysed();
    analysing = controller.analysisRunning();
  }

  /** Brings visibility, buttons, timers and animations in line with the controller. */
  void sync() {
    boolean open = controller.isOpen();
    if (open != isVisible()) {
      setVisible(open);
    }
    if (open && !tickTimer.isRunning()) {
      tickTimer.start();
    } else if (!open) {
      tickTimer.stop();
      animationTimer.stop();
      settingsOpen = false;
      popup.dismiss();
    }
    GrillSession session = controller.session();
    long now = clock.getAsLong();
    if (session != null
        && (session != seenSession || session.index() != seenIndex)
        && controller.ownsBoard()) {
      seenSession = session; // a new round starts at the index the last one may have ended on
      seenIndex = session.index();
      slideAt = now;
      popAt = -1;
      seenRevealed = false;
      queuedPopup = null;
      popup.dismiss();
    }
    if (controller.phase() == GrillMeController.Phase.ANSWERING && controller.award() == null) {
      seenAward = null;
    }
    GrillSession.Award award = controller.award();
    if (award != null && award != seenAward) {
      seenAward = award;
      popAt = now;
      if (award.firstTry()) {
        fillAt = now;
        fillIndex = session.index();
      }
      if (award.total() > 0) {
        scoreFrom = shownScore;
        scoreTo = session.score();
        scoreAt = now;
      }
      if (award.firstTry() && award.grade().verdict() == GrillVerdict.PERFECT) {
        ensoAt = now;
      }
      showPopup(award);
    } else if (controller.revealed() && !seenRevealed && controller.award() == null) {
      seenRevealed = true;
      popAt = now;
      showRevealedPopup();
    }
    if (controller.fightMove() > seenFightMove
        && controller.phase() == GrillMeController.Phase.ANSWERING) {
      popAt = now;
      afterPopup(this::showFightPopup);
    }
    seenFightMove = controller.fightMove();
    if (controller.fightWon() && !seenFightWon) {
      seenFightWon = true;
      afterPopup(this::showFightWonPopup);
    } else if (!controller.fightWon()) {
      seenFightWon = false;
    }
    if (queuedPopup != null && !popup.showing()) {
      Runnable next = queuedPopup;
      queuedPopup = null;
      next.run();
    }
    if (session != null) {
      if (session.streak() > seenStreak) {
        streakAt = now;
      }
      seenStreak = session.streak();
    } else {
      seenStreak = 0;
    }
    if (session != null && scoreAt < 0) {
      shownScore = session.score();
    }
    if (controller.phase() == GrillMeController.Phase.SUMMARY && starsAt < 0) {
      starsAt = now;
    } else if (controller.phase() != GrillMeController.Phase.SUMMARY) {
      starsAt = -1;
    }
    if (controller.phase() == GrillMeController.Phase.SETUP && session == null) {
      shownScore = 0;
    }
    String next = signature();
    if (!next.equals(signature)) {
      signature = next;
      configureButtons();
      revalidate();
      doLayout();
      repaint();
    }
    if (animating(now) && !animationTimer.isRunning()) {
      animationTimer.start();
    }
    syncClawd(open);
  }

  /** Clawd's pop-up on the board for an answer, with a line that fits it. */
  private void showPopup(GrillSession.Award award) {
    if (!settings.popups()) {
      return;
    }
    GrillQuips.Kind kind = GrillQuips.kind(award, settings.roast());
    if (kind == null) {
      return;
    }
    if (controller.fightWon()) {
      return; // "Fight won!" says it for this answer
    }
    GrillGrade grade = award.grade();
    GrillVerdict verdict = grade.verdict();
    // In a fight Clawd plays the engine's reply himself; his stone lands as it is played.
    int[] reply = controller.pendingReplyPoint();
    boolean clawd = settings.clawd().isOn();
    popup.show(
        new GrillPopup.Content(
            quips.pick(kind),
            kind.tone,
            GrillMeStyle.verdictColor(verdict, grade.gameMove()),
            verdict,
            grade.gameMove(),
            !clawd ? null : reply != null ? ClawdScene.Kind.PLAY_STONE : scene(award),
            reply,
            !controller.session().current().puzzle().black()),
        withPoint(boardMarks(), reply),
        controller.boardRows());
  }

  private static List<int[]> withPoint(List<int[]> marks, int[] point) {
    if (point == null) {
      return marks;
    }
    List<int[]> all = new ArrayList<>(marks);
    all.add(point);
    return all;
  }

  /** Shows a pop-up now, or after the one on the board when one is playing. */
  private void afterPopup(Runnable show) {
    if (popup.showing()) {
      queuedPopup = show;
    } else {
      show.run();
    }
  }

  /** The fight is played out: Clawd's sword slash, and the whole fight numbered on the board. */
  private void showFightWonPopup() {
    if (!settings.popups() || !controller.fightWon()) {
      return;
    }
    popup.show(
        new GrillPopup.Content(
            quips.pick(GrillQuips.Kind.FIGHT_WON),
            GrillQuips.Tone.RIGHT,
            GrillMeStyle.PERFECT,
            GrillVerdict.PERFECT,
            false,
            settings.clawd().isOn() ? ClawdScene.Kind.SLASH : null,
            null,
            false),
        controller.marks().sequence(),
        controller.boardRows());
  }

  /**
   * Clawd's scene for an answer: a sword slash for a perfect first try, a wave from below the board
   * for a good one, a puzzled peek from the side for a close one, and a knock on the screen for a
   * miss.
   */
  static ClawdScene.Kind scene(GrillSession.Award award) {
    GrillGrade grade = award.grade();
    GrillVerdict verdict = grade.verdict();
    if (grade.gameMove() || verdict == GrillVerdict.MISS) {
      return ClawdScene.Kind.KNOCK;
    }
    if (verdict == GrillVerdict.BETTER) {
      return ClawdScene.Kind.PEEK_SIDE;
    }
    if (verdict == GrillVerdict.PERFECT && award.firstTry()) {
      return ClawdScene.Kind.SLASH;
    }
    return ClawdScene.Kind.PEEK_UP;
  }

  private void showRevealedPopup() {
    if (!settings.popups()) {
      return;
    }
    // Clawd plays the engine's move himself.
    int[] best = controller.marks().best();
    boolean black = controller.session() == null || controller.session().current().puzzle().black();
    popup.show(
        new GrillPopup.Content(
            quips.pick(GrillQuips.Kind.REVEALED),
            GrillQuips.Tone.CLOSE,
            GrillMeStyle.ACCENT,
            null,
            false,
            settings.clawd().isOn() && best != null ? ClawdScene.Kind.PLAY_STONE : null,
            best,
            black),
        boardMarks(),
        controller.boardRows());
  }

  /** The engine hit back: the fight goes on and the player has to answer again. */
  private void showFightPopup() {
    if (!settings.popups()
        || controller.phase() != GrillMeController.Phase.ANSWERING
        || controller.fightMove() < 2) {
      return;
    }
    int[] reply =
        controller.replyMove() == null
            ? null
            : featurecat.lizzie.rules.Board.convertNameToCoordinates(
                controller.replyMove(), controller.boardRows());
    popup.show(
        new GrillPopup.Content(
            quips.pick(GrillQuips.Kind.FIGHT),
            GrillQuips.Tone.CLOSE,
            GrillMeStyle.ACCENT,
            null,
            false,
            null,
            null,
            false),
        reply == null ? boardMarks() : List.of(reply),
        controller.boardRows());
  }

  private List<int[]> boardMarks() {
    GrillBoardMarks marks = controller.marks();
    List<int[]> points = new ArrayList<>();
    for (int[] point : new int[][] {marks.answer(), marks.best(), marks.gameMove()}) {
      if (point != null) {
        points.add(point);
      }
    }
    return points;
  }

  /** Clawd stands on the header line and reacts to the answers. */
  private void syncClawd(boolean open) {
    if (!open) {
      if (clawdMoment != null) {
        clawd.stop();
        clawdMoment = null;
      }
      clawd.setVisible(false);
      return;
    }
    if (clawdMoment == null) {
      clawd.start();
    }
    GrillClawdCues.Moment moment = GrillClawdCues.of(controller);
    Act reaction = GrillClawdCues.reaction(clawdMoment, moment);
    boolean onBoard = popup.clawdOnBoard();
    if (reaction != null && reaction != Act.HELLO && onBoard) {
      reaction = null; // Clawd acts it out on the board instead
    }
    clawd.show(GrillClawdCues.mood(moment), reaction, GrillClawdCues.mark(moment));
    clawdMoment = moment;
    // While he is out on the board, his place in the header stays empty.
    clawd.setVisible(clawd.wanted() && !onBoard);
  }

  private void clawdTurnedOff() {
    clawd.setVisible(clawd.wanted());
    repaint();
  }

  CoachClawd clawd() {
    return clawd;
  }

  private String signature() {
    GrillSession session = controller.session();
    return controller.phase()
        + "|"
        + settingsOpen
        + "|"
        + (session == null ? -1 : session.index())
        + "|"
        + (session == null ? -1 : session.score())
        + "|"
        + controller.visits()
        + "|"
        + controller.away()
        + "|"
        + controller.revealed()
        + "|"
        + controller.followingUp()
        + "|"
        + (controller.ownsBoard() && controller.bestKnown())
        + "|"
        + controller.followUpKnown()
        + "|"
        + controller.fightMove()
        + "|"
        + controller.fightGoesOn()
        + "|"
        + System.identityHashCode(controller.award())
        + "|"
        + (session != null && session.current() != null && session.current().hinted())
        + "|"
        + blunders.size()
        + "|"
        + analysed
        + "|"
        + analysing
        + "|"
        + getWidth()
        + "x"
        + getHeight();
  }

  private boolean animating(long now) {
    return controller.phase() == GrillMeController.Phase.CHECKING
        || within(popAt, POP_MILLIS, now)
        || within(scoreAt, COUNT_MILLIS, now)
        || within(slideAt, SLIDE_MILLIS, now)
        || within(ensoAt, ENSO_MILLIS, now)
        || within(starsAt, STAR_MILLIS, now)
        || within(streakAt, POP_MILLIS, now)
        || within(fillAt, FILL_MILLIS, now);
  }

  private static boolean within(long start, long duration, long now) {
    return start >= 0 && now - start <= duration;
  }

  private static double progress(long start, long duration, long now) {
    if (start < 0) return 1;
    return Math.max(0, Math.min(1, (now - start) / (double) duration));
  }

  private void animate() {
    long now = clock.getAsLong();
    if (scoreAt >= 0) {
      double t = GrillMeStyle.easeOut(progress(scoreAt, COUNT_MILLIS, now));
      shownScore = (int) Math.round(scoreFrom + (scoreTo - scoreFrom) * t);
      if (t >= 1) {
        scoreAt = -1;
        shownScore = scoreTo;
      }
    }
    if (!animating(now)) {
      animationTimer.stop();
    }
    repaint();
  }

  // ---- buttons ----

  private void configureButtons() {
    GrillMeController.Phase phase = controller.phase();
    GrillSession session = controller.session();
    boolean setup = phase == GrillMeController.Phase.SETUP && !settingsOpen;
    blackCard.setVisible(setup);
    whiteCard.setVisible(setup);
    bothCard.setVisible(setup);
    analyseButton.setVisible(setup && blunders.isEmpty() && !analysing);
    analyseButton.setText(text("GrillMe.analyse", "Analyse game"));
    if (setup) {
      int black = GrillPicker.count(blunders, GrillPicker.Side.BLACK);
      int white = GrillPicker.count(blunders, GrillPicker.Side.WHITE);
      int both = GrillPicker.count(blunders, GrillPicker.Side.BOTH);
      blackCard.setTexts(sideTitle(GrillPicker.Side.BLACK), count(black));
      whiteCard.setTexts(sideTitle(GrillPicker.Side.WHITE), count(white));
      bothCard.setTexts(sideTitle(GrillPicker.Side.BOTH), count(both));
      blackCard.setEnabled(black > 0);
      whiteCard.setEnabled(white > 0);
      bothCard.setEnabled(both > 0);
    }
    for (GrillToggle toggle : toggles()) {
      toggle.setVisible(settingsOpen);
    }
    hintsToggle.setText(text("GrillMe.settings.hints", "Show AI hints"));
    clawdToggle.setText(text("GrillMe.settings.clawd", "Show Clawd"));
    popupsToggle.setText(text("GrillMe.settings.popups", "Pop-ups"));
    roastToggle.setText(text("GrillMe.settings.roast", "Roast my misses"));
    hintsToggle.set(settings.hints(), false);
    clawdToggle.set(settings.clawd().isOn(), false);
    popupsToggle.set(settings.popups(), false);
    roastToggle.set(settings.roast(), false);
    doneButton.setVisible(settingsOpen);
    doneButton.setText(text("GrillMe.done", "Done"));
    gearButton.setToolTipText(text("GrillMe.settings", "Settings"));
    closeButton.setToolTipText(text("GrillMe.close", "Close"));
    primaryButton.setVisible(false);
    leftButton.setVisible(false);
    rightButton.setVisible(false);
    quietButton.setVisible(false);
    backButton.setVisible(false);
    endButton.setVisible(controller.ownsBoard() && !settingsOpen);
    endButton.setText(text("GrillMe.end", "End round"));
    if (settingsOpen) {
      return;
    }
    String reveal = text("GrillMe.showAnswer", "Show answer");
    String tryAgain = text("GrillMe.tryAgain", "Try again");
    String skip = text("GrillMe.skip", "Skip");
    String followUp = text("GrillMe.followUp", "See follow-up");
    switch (phase) {
      case ANSWERING:
        if (session.current().hinted() || controller.revealed()) {
          two(reveal, controller::reveal, null, null);
          leftButton.setEnabled(controller.bestKnown());
        } else {
          two(text("GrillMe.hint", "Hint"), controller::hint, reveal, controller::reveal);
          leftButton.setEnabled(controller.bestKnown());
          rightButton.setEnabled(controller.bestKnown());
        }
        quiet(skip, controller::skip);
        break;
      case CHECKING:
      case REPLYING:
        quiet(skip, controller::skip);
        break;
      case JUDGED:
        if (controller.fightGoesOn()) {
          primary(text("GrillMe.fight.continue", "Keep fighting"), controller::reply);
          quiet(skip, controller::skip);
          break;
        }
        boolean last = session != null && session.index() >= session.size() - 1;
        primary(
            last ? text("GrillMe.results", "See results") : text("GrillMe.next", "Next"),
            controller::next);
        two(tryAgain, controller::retry, followUp, controller::followUp);
        rightButton.setEnabled(controller.followUpKnown());
        break;
      case NO_ENGINE:
        primary(text("GrillMe.checkAgain", "Check again"), controller::checkAgain);
        two(tryAgain, controller::retry, skip, controller::skip);
        break;
      case SUMMARY:
        int missed = session == null ? 0 : session.notSolvedFirstTry().size();
        if (missed > 0) {
          primary(
              format("GrillMe.retryMissed", "Retry {0} missed", missed), controller::retryMissed);
          two(text("GrillMe.done", "Done"), controller::close, null, null);
        } else {
          primary(text("GrillMe.done", "Done"), controller::close);
        }
        break;
      default:
        break;
    }
    backButton.setText(text("GrillMe.back", "Back to the puzzle"));
    backButton.setVisible(controller.ownsBoard() && controller.away() && !controller.followingUp());
  }

  private List<GrillToggle> toggles() {
    return List.of(hintsToggle, clawdToggle, popupsToggle, roastToggle);
  }

  private void primary(String label, Runnable action) {
    primaryButton.setText(label);
    primaryButton.setVisible(true);
    primaryButton.setEnabled(true);
    primaryAction = action;
  }

  private void two(String left, Runnable leftRun, String right, Runnable rightRun) {
    leftButton.setText(left);
    leftButton.setVisible(true);
    leftButton.setEnabled(true);
    leftAction = leftRun;
    if (right != null) {
      rightButton.setText(right);
      rightButton.setVisible(true);
      rightButton.setEnabled(true);
      rightAction = rightRun;
    }
  }

  private void quiet(String label, Runnable action) {
    quietButton.setText(label);
    quietButton.setVisible(true);
    quietButton.setEnabled(true);
    quietAction = action;
  }

  // ---- layout ----

  @Override
  public void doLayout() {
    sizes = Sizes.of(getHeight());
    int width = getWidth();
    int inner = width - PAD * 2;
    closeButton.setBounds(width - PAD - ICON_BUTTON, 17, ICON_BUTTON, ICON_BUTTON);
    gearButton.setBounds(width - PAD - ICON_BUTTON * 2 - 8, 17, ICON_BUTTON, ICON_BUTTON);
    // Clawd hosts from the left of the header line, across from the buttons.
    clawd.setBounds(
        PAD - clawd.scaledArtLeft(),
        HEADER - clawd.scaledHeight(),
        clawd.scaledWidth(),
        clawd.scaledHeight());
    GrillMeController.Phase phase = controller.phase();
    Graphics2D g = (Graphics2D) getGraphicsForMeasure();
    try {
      int y;
      if (settingsOpen) {
        y = SETTINGS_TOP;
        for (GrillToggle toggle : toggles()) {
          toggle.setBounds(PAD, y, inner, GrillToggle.HEIGHT);
          y += GrillToggle.HEIGHT + 12;
        }
        doneButton.setBounds(PAD, y + 8, inner, sizes.button());
        return;
      }
      if (phase == GrillMeController.Phase.SETUP) {
        y = HEADER + 22;
        y += paragraphHeight(g, introRuns(), 20, inner, 28) + 18;
        y += 26 + 14;
        setupChoicesTop = y;
        for (GrillChoiceCard choice : new GrillChoiceCard[] {blackCard, whiteCard, bothCard}) {
          choice.setBounds(PAD, y, inner, sizes.choice());
          y += sizes.choice() + sizes.below(12, 6);
        }
        if (analyseButton.isVisible()) {
          y += cardHeight(g, emptyRuns(), inner) + sizes.gap();
          analyseButton.setBounds(PAD, y, inner, sizes.button());
        }
        return;
      }
      if (phase == GrillMeController.Phase.SUMMARY) {
        y = summaryTilesTop() + sizes.stats() + sizes.below(18, sizes.stats() == 0 ? 0 : 10);
        summaryChipsTop = y;
        GrillSession session = controller.session();
        int rows = session == null ? 0 : (session.size() + CHIPS - 1) / CHIPS;
        y += rows * (sizes.tile() + sizes.below(8, 6)) + sizes.below(12, 6);
        placeButtons(y, inner);
        return;
      }
      y = statsTop() + (sizes.stats() == 0 ? 0 : sizes.stats() + sizes.gap());
      promptTop = y;
      y += sizes.prompt() + sizes.gap();
      statusTop = y;
      statusHeight = statusHeight(g, inner);
      y += statusHeight;
      if (backButton.isVisible()) {
        backButton.setBounds(PAD, y, inner, sizes.below(52, 42));
        y += sizes.below(52, 42) + sizes.gap();
      } else if (statusHeight > 0) {
        y += sizes.gap();
      }
      placeButtons(y, inner);
    } finally {
      g.dispose();
    }
  }

  private static int progressTop() {
    return HEADER + 8;
  }

  private int statsTop() {
    return progressTop() + PROGRESS_HEIGHT + sizes.gap();
  }

  private int summaryTilesTop() {
    return HEADER + 142 + sizes.gap();
  }

  private int placeButtons(int y, int inner) {
    int pair = sizes.below(52, 42);
    int quiet = sizes.below(46, 38);
    int gap = sizes.below(10, 6);
    if (primaryButton.isVisible()) {
      primaryButton.setBounds(PAD, y, inner, sizes.button());
      y += sizes.button() + gap;
    }
    if (leftButton.isVisible() && rightButton.isVisible()) {
      int half = (inner - 10) / 2;
      leftButton.setBounds(PAD, y, half, pair);
      rightButton.setBounds(PAD + inner - half, y, half, pair);
      y += pair + gap;
    } else if (leftButton.isVisible()) {
      leftButton.setBounds(PAD, y, inner, pair);
      y += pair + gap;
    }
    if (quietButton.isVisible() && endButton.isVisible()) {
      int half = (inner - 10) / 2;
      quietButton.setBounds(PAD, y, half, quiet);
      endButton.setBounds(PAD + inner - half, y, half, quiet);
      y += quiet + 8;
    } else if (quietButton.isVisible() || endButton.isVisible()) {
      (quietButton.isVisible() ? quietButton : endButton).setBounds(PAD, y, inner, quiet);
      y += quiet + 8;
    }
    return y;
  }

  private Graphics getGraphicsForMeasure() {
    Graphics graphics = getGraphics();
    if (graphics == null) {
      graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
    }
    GrillMeStyle.smooth((Graphics2D) graphics);
    return graphics;
  }

  private static int paragraphHeight(
      Graphics2D g, List<GrillMeStyle.Run> runs, int size, int width, int lineHeight) {
    return GrillMeStyle.wrap(g, runs, size, width).size() * lineHeight;
  }

  /** The height of {@link #paintTextCard} with {@code runs}: nothing without words. */
  private static int cardHeight(Graphics2D g, List<GrillMeStyle.Run> runs, int inner) {
    int text = paragraphHeight(g, runs, 19, inner - CARD_PAD * 2, 26);
    return text == 0 ? 0 : text + 28;
  }

  private int statusHeight(Graphics2D g, int inner) {
    switch (controller.phase()) {
      case ANSWERING:
        return cardHeight(g, answeringRuns(), inner);
      case CHECKING:
      case REPLYING:
        return 84;
      case JUDGED:
        return verdictCardHeight();
      case NO_ENGINE:
        return cardHeight(g, noEngineRuns(), inner);
      default:
        return 0;
    }
  }

  private int verdictCardHeight() {
    GrillSession.Award award = controller.award();
    int height = verdictHead();
    if (award != null && award.firstTry() && award.streakBonus() > 0) {
      height += sizes.bonus();
    }
    return height + 10 + rows().size() * sizes.row() + sizes.below(12, 6);
  }

  /** Down to the line under the verdict's badge and title, 48 px tall. */
  private int verdictHead() {
    return sizes.below(18 + 48 + 8, 10 + 48 + 2);
  }

  // ---- painting ----

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      BufferedImage scenery = background();
      if (scenery != null) {
        g.drawImage(scenery, 0, 0, null);
      } else {
        g.setColor(GrillMeStyle.BACKGROUND);
        g.fillRect(0, 0, getWidth(), getHeight());
      }
      g.setColor(GrillMeStyle.CARD_EDGE);
      g.fillRect(0, 0, 1, getHeight());
      paintHeader(g);
      GrillMeStyle.smooth(g);
      long now = clock.getAsLong();
      int inner = getWidth() - PAD * 2;
      if (settingsOpen) {
        paintSettings(g);
        return;
      }
      switch (controller.phase()) {
        case SETUP:
          paintSetup(g, inner);
          break;
        case SUMMARY:
          paintSummary(g, inner, now);
          break;
        case CLOSED:
          break;
        default:
          paintRound(g, inner, now);
          break;
      }
    } finally {
      g.dispose();
    }
  }

  /** The painting behind the panel, scaled to cover it and kept to its bottom. */
  private BufferedImage background() {
    int width = getWidth();
    int height = getHeight();
    if (width <= 0 || height <= 0) {
      return null;
    }
    if (background == null || background.getWidth() != width || background.getHeight() != height) {
      background = GrillScenery.cover(width, height);
    }
    return background;
  }

  /** The solid band across the top: it holds Clawd, the buttons and every line without a card. */
  private void paintHeader(Graphics2D g) {
    int bottom = headerBottom();
    g.setColor(GrillMeStyle.CARD);
    g.fillRect(0, 0, getWidth(), bottom);
    g.setColor(GrillMeStyle.CARD_EDGE);
    g.fillRect(0, bottom, getWidth(), 1);
  }

  private int headerBottom() {
    if (settingsOpen) {
      return SETTINGS_TOP - 14;
    }
    switch (controller.phase()) {
      case SETUP:
        return setupChoicesTop - 14;
      case SUMMARY:
        return summaryTilesTop() - sizes.gap();
      default:
        return progressTop() + PROGRESS_HEIGHT;
    }
  }

  private void paintSettings(Graphics2D g) {
    String title = text("GrillMe.settings", "Settings");
    g.setFont(GrillMeStyle.font(title, Font.BOLD, 24));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(title, PAD, HEADER + 38);
  }

  private void paintSetup(Graphics2D g, int inner) {
    List<GrillMeStyle.Line> intro = GrillMeStyle.wrap(g, introRuns(), 20, inner);
    GrillMeStyle.paintLines(g, intro, 20, PAD, HEADER + 22 + 21, 28);
    String choose = text("GrillMe.choose", "Whose blunders?");
    g.setFont(GrillMeStyle.font(choose, Font.BOLD, 19));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(choose, PAD, setupChoicesTop - 14 - 14);
    if (analyseButton.isVisible() || (blunders.isEmpty() && analysing)) {
      int top = setupChoicesTop + 3 * (sizes.choice() + sizes.below(12, 6));
      paintTextCard(g, emptyRuns(), top, inner);
    }
  }

  private void paintRound(Graphics2D g, int inner, long now) {
    GrillSession session = controller.session();
    if (session == null) {
      return;
    }
    paintProgress(g, session, progressTop(), inner, now);
    paintStats(g, session, statsTop(), inner, now);
    double slide = GrillMeStyle.easeOut(progress(slideAt, SLIDE_MILLIS, now));
    Graphics2D card = (Graphics2D) g.create();
    try {
      card.setComposite(
          AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0.05, slide)));
      card.translate((1 - slide) * 28, 0);
      paintPrompt(card, session, inner);
    } finally {
      card.dispose();
    }
    switch (controller.phase()) {
      case ANSWERING:
        paintTextCard(g, answeringRuns(), statusTop, inner);
        break;
      case CHECKING:
        paintChecking(g, inner, text("GrillMe.checking", "Checking…"));
        break;
      case REPLYING:
        paintChecking(g, inner, text("GrillMe.fight.replying", "AI answers…"));
        break;
      case JUDGED:
        paintVerdict(g, inner, now);
        break;
      case NO_ENGINE:
        paintTextCard(g, noEngineRuns(), statusTop, inner);
        break;
      default:
        break;
    }
  }

  /** A row of segments, one per puzzle, each filling with the colour of how it went. */
  private void paintProgress(Graphics2D g, GrillSession session, int y, int inner, long now) {
    String count = (Math.min(session.index() + 1, session.size())) + "/" + session.size();
    g.setFont(GrillMeStyle.font(count, Font.BOLD, 20));
    FontMetrics metrics = g.getFontMetrics();
    int countWidth = metrics.stringWidth(count);
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(count, PAD + inner - countWidth, y + 15);
    int available = inner - countWidth - 14;
    int n = session.size();
    int gap = n > 14 ? 3 : 4;
    double segment = (available - gap * (n - 1)) / (double) Math.max(1, n);
    for (int i = 0; i < n; i++) {
      GrillSession.Entry entry = session.entries().get(i);
      int x = PAD + (int) Math.round(i * (segment + gap));
      int w = (int) Math.round(segment);
      g.setColor(GrillMeStyle.TRACK);
      g.fillRoundRect(x, y + 6, w, 6, 6, 6);
      Color color = null;
      double fill = 1;
      if (i == session.index()
          && controller.ownsBoard()
          && entry.outcome() == GrillSession.Outcome.PENDING) {
        color = GrillMeStyle.TEXT;
      } else if (entry.outcome() != GrillSession.Outcome.PENDING) {
        color = GrillMeStyle.outcomeColor(entry.outcome());
        if (i == fillIndex) {
          fill = GrillMeStyle.easeOut(progress(fillAt, FILL_MILLIS, now));
        }
      }
      if (color != null) {
        g.setColor(color);
        g.fillRoundRect(x, y + 6, Math.max(6, (int) Math.round(w * fill)), 6, 6, 6);
      }
    }
  }

  private void paintStats(Graphics2D g, GrillSession session, int y, int inner, long now) {
    double pop =
        within(streakAt, POP_MILLIS, now)
            ? GrillMeStyle.settle(progress(streakAt, POP_MILLIS, now))
            : 1;
    paintStats(
        g,
        y,
        inner,
        Integer.toString(shownScore),
        Integer.toString(session.streak()),
        pop,
        session.solvedFirstTry() + "/" + session.size());
  }

  /** One card with the points, the streak and the solved puzzles side by side. */
  private void paintStats(
      Graphics2D g, int y, int inner, String score, String streak, double pop, String solved) {
    if (sizes.stats() == 0) {
      return;
    }
    GrillMeStyle.paintCard(g, PAD, y, inner, sizes.stats(), GrillMeStyle.CARD);
    int column = inner / 3;
    paintStat(g, PAD, y, column, Stat.SCORE, score, 1);
    paintStat(g, PAD + column, y, column, Stat.STREAK, streak, pop);
    paintStat(g, PAD + column * 2, y, column, Stat.SOLVED, solved, 1);
    g.setColor(GrillMeStyle.CARD_EDGE);
    int inset = sizes.below(14, 9);
    g.fillRect(PAD + column, y + inset, 1, sizes.stats() - inset * 2);
    g.fillRect(PAD + column * 2, y + inset, 1, sizes.stats() - inset * 2);
  }

  private enum Stat {
    SCORE,
    STREAK,
    SOLVED
  }

  /** A drawn icon and a big number; no label, the icon says what it counts. */
  private void paintStat(
      Graphics2D g, int x, int y, int width, Stat stat, String value, double iconScale) {
    int cy = y + sizes.stats() / 2;
    int iconX = x + 24;
    Graphics2D icon = (Graphics2D) g.create();
    try {
      icon.translate(iconX, cy);
      icon.scale(iconScale, iconScale);
      switch (stat) {
        case SCORE:
          GrillMeStyle.paintStar(icon, 0, -1, 12);
          break;
        case STREAK:
          GrillMeStyle.paintFlame(icon, 0, 13, 26);
          break;
        case SOLVED:
        default:
          GrillMeStyle.paintTick(icon, 0, 0, 11, GrillMeStyle.GOLD);
          break;
      }
    } finally {
      icon.dispose();
    }
    int room = width - 46 - 10;
    int size = 28;
    Font font = GrillMeStyle.font(value, Font.BOLD, size);
    while (size > 18 && g.getFontMetrics(font).stringWidth(value) > room) {
      font = GrillMeStyle.font(value, Font.BOLD, --size);
    }
    g.setFont(font);
    FontMetrics metrics = g.getFontMetrics();
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(value, x + 44, cy + (metrics.getAscent() - metrics.getDescent()) / 2);
  }

  private void paintPrompt(Graphics2D g, GrillSession session, int inner) {
    GrillPuzzle puzzle = controller.puzzle();
    if (session.current() == null || puzzle == null) {
      return;
    }
    int top = promptTop;
    GrillMeStyle.paintCard(g, PAD, top, inner, sizes.prompt(), GrillMeStyle.CARD);
    int x = PAD + 18;
    int row1 = top + sizes.below(36, 31);
    GrillMeStyle.paintStone(g, x + 15, row1 - 8, 15, puzzle.black());
    String toPlay =
        puzzle.black()
            ? text("GrillMe.toPlay.black", "Black to play")
            : text("GrillMe.toPlay.white", "White to play");
    g.setFont(GrillMeStyle.font(toPlay, Font.BOLD, 23));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(toPlay, x + 40, row1);
    String move = format("GrillMe.moveNumber", "Move {0}", puzzle.moveNumber());
    g.setFont(GrillMeStyle.font(move, Font.BOLD, 18));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(move, PAD + inner - 18 - g.getFontMetrics().stringWidth(move), row1 - 1);
    int row2 = top + sizes.below(82, 69);
    if (controller.fightMove() > 1) {
      paintFightRow(g, puzzle, x, row2, inner);
      return;
    }
    String beat = text("GrillMe.beat", "Beat");
    g.setFont(GrillMeStyle.font(beat, Font.BOLD, 21));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(beat, x, row2);
    int crossX = x + g.getFontMetrics().stringWidth(beat) + 20;
    GrillMeStyle.paintCross(g, crossX, row2 - 8, 7, 4f, GrillMeStyle.MISS);
    g.setFont(GrillMeStyle.font(puzzle.gameMove(), Font.BOLD, 27));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(puzzle.gameMove(), crossX + 16, row2 + 1);
    boolean byPoints = controller.decided() && puzzle.hasScore();
    String lost = byPoints ? points(puzzle.gameScoreLoss()) : loss(puzzle.gameWinrateLoss());
    paintRight(g, lost, 25, PAD + inner - 18, row2, GrillMeStyle.MISS);
  }

  /** In a fight: the engine's reply to answer, and which move of the fight this is. */
  private void paintFightRow(Graphics2D g, GrillPuzzle puzzle, int x, int row2, int inner) {
    String ai = text("GrillMe.aiMove", "AI");
    g.setFont(GrillMeStyle.font(ai, Font.BOLD, 21));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(ai, x, row2);
    int stoneX = x + g.getFontMetrics().stringWidth(ai) + 22;
    GrillMeStyle.paintStone(g, stoneX, row2 - 8, 11, !puzzle.black());
    String reply = controller.replyMove() == null ? "" : controller.replyMove();
    g.setFont(GrillMeStyle.font(reply, Font.BOLD, 27));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(reply, stoneX + 18, row2 + 1);
    String step = format("GrillMe.fight.step", "Fight {0}", controller.fightMove());
    paintRight(g, step, 23, PAD + inner - 18, row2, GrillMeStyle.ACCENT);
  }

  /** A word or number ending at {@code right}; returns its width. */
  private static int paintRight(
      Graphics2D g, String text, int size, int right, int baseline, Color color) {
    g.setFont(GrillMeStyle.font(text, Font.BOLD, size));
    int width = g.getFontMetrics().stringWidth(text);
    g.setColor(color);
    g.drawString(text, right - width, baseline);
    return width;
  }

  private void paintChecking(Graphics2D g, int inner, String label) {
    int y = statusTop;
    GrillMeStyle.paintCard(g, PAD, y, inner, 84, GrillMeStyle.CARD);
    g.setFont(GrillMeStyle.font(label, Font.BOLD, 22));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(label, PAD + 18, y + 36);
    String detail = controller.visits() + "/" + controller.target();
    g.setFont(GrillMeStyle.font(detail, Font.BOLD, 19));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(detail, PAD + inner - 18 - g.getFontMetrics().stringWidth(detail), y + 35);
    double done =
        featurecat.lizzie.training.GrillCheck.progress(controller.visits(), controller.target());
    int barWidth = inner - 36;
    g.setColor(GrillMeStyle.TRACK);
    g.fillRoundRect(PAD + 18, y + 56, barWidth, 6, 6, 6);
    g.setColor(GrillMeStyle.ACCENT);
    g.fillRoundRect(
        PAD + 18, y + 56, Math.max(6, (int) Math.round(barWidth * Math.max(0.04, done))), 6, 6, 6);
  }

  /** A few words on a card of their own, so they never lie on the painting. */
  private static void paintTextCard(Graphics2D g, List<GrillMeStyle.Run> runs, int top, int inner) {
    int height = cardHeight(g, runs, inner);
    if (height == 0) {
      return;
    }
    GrillMeStyle.paintCard(g, PAD, top, inner, height, GrillMeStyle.CARD);
    GrillMeStyle.paintLines(
        g,
        GrillMeStyle.wrap(g, runs, 19, inner - CARD_PAD * 2),
        19,
        PAD + CARD_PAD,
        top + 14 + 19,
        26);
  }

  /**
   * The verdict: a card with the rating's colour down its edge that rises in, its icon and title
   * set down as it lands, the points earned and the moves compared.
   */
  private void paintVerdict(Graphics2D g, int inner, long now) {
    GrillGrade grade = controller.grade();
    GrillSession.Award award = controller.award();
    Color color =
        grade == null
            ? GrillMeStyle.ACCENT
            : GrillMeStyle.verdictColor(grade.verdict(), grade.gameMove());
    double rise = GrillMeStyle.easeOut(progress(popAt, RISE_MILLIS, now));
    Graphics2D sheet = (Graphics2D) g.create();
    try {
      sheet.setComposite(
          AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0.05, rise)));
      sheet.translate(0, (1 - rise) * 16);
      paintVerdictSheet(sheet, inner, now, grade, award, color);
    } finally {
      sheet.dispose();
    }
  }

  private void paintVerdictSheet(
      Graphics2D g, int inner, long now, GrillGrade grade, GrillSession.Award award, Color color) {
    int top = statusTop;
    GrillMeStyle.paintRatedCard(g, PAD, top, inner, statusHeight, GrillMeStyle.CARD, color);
    int cx = PAD + 18 + 24;
    int cy = top + sizes.below(18, 10) + 24;
    boolean perfect = grade != null && grade.verdict() == GrillVerdict.PERFECT && !grade.gameMove();
    double pop = GrillMeStyle.settle(progress(popAt, POP_MILLIS, now));
    double stamp = 1 + (1 - Math.min(1, progress(popAt, POP_MILLIS, now))) * 0.35;
    Graphics2D badge = (Graphics2D) g.create();
    try {
      badge.translate(cx, cy);
      badge.scale(pop, pop);
      if (grade != null) {
        GrillMeStyle.paintVerdictIcon(
            badge,
            grade.verdict(),
            grade.gameMove(),
            0,
            0,
            perfect ? 19 : 22,
            color,
            GrillMeStyle.ON_COLOR);
      } else {
        badge.setColor(color);
        badge.fillOval(-22, -22, 44, 44);
        badge.setColor(GrillMeStyle.ON_COLOR);
        badge.setFont(GrillMeStyle.font("AI", Font.BOLD, 20));
        FontMetrics m = badge.getFontMetrics();
        badge.drawString("AI", -m.stringWidth("AI") / 2, (m.getAscent() - m.getDescent()) / 2);
      }
    } finally {
      badge.dispose();
    }
    if (perfect) {
      double drawn = GrillMeStyle.easeOut(progress(ensoAt, ENSO_MILLIS, now));
      GrillMeStyle.paintEnso(g, cx, cy, 26, drawn, color);
    }
    String title = verdictTitle(grade);
    int textX = cx + 24 + 14;
    boolean scored = award != null && award.firstTry();
    int pointsWidth = 0;
    if (scored && award.total() > 0) {
      String total = "+" + award.total();
      pointsWidth = paintRight(g, total, 26, PAD + inner - 18, cy + 9, GrillMeStyle.GOLD);
    }
    Graphics2D titleG = (Graphics2D) g.create();
    try {
      int room = PAD + inner - 16 - pointsWidth - (pointsWidth > 0 ? 12 : 0) - textX;
      int size = 28;
      Font font = GrillMeStyle.font(title, Font.BOLD, size);
      while (size > 18 && titleG.getFontMetrics(font).stringWidth(title) > room) {
        font = GrillMeStyle.font(title, Font.BOLD, --size);
      }
      titleG.setFont(font);
      FontMetrics metrics = titleG.getFontMetrics();
      String shown = GrillChoiceCard.fit(title, metrics, room);
      int baseline = cy + (metrics.getAscent() - metrics.getDescent()) / 2;
      // Stamped on: it lands from a little larger, anchored at its left edge.
      titleG.translate(textX, baseline);
      titleG.scale(stamp, stamp);
      titleG.setColor(GrillMeStyle.TEXT);
      titleG.drawString(shown, 0, 0);
    } finally {
      titleG.dispose();
    }
    int y = top + verdictHead();
    if (scored && award.streakBonus() > 0) {
      String bonus = "+" + award.streakBonus();
      GrillMeStyle.paintFlame(g, PAD + 18 + 10, y + 26, 24);
      g.setFont(GrillMeStyle.font(bonus, Font.BOLD, 21));
      g.setColor(GrillMeStyle.GOLD);
      g.drawString(bonus, PAD + 18 + 28, y + 23);
      y += sizes.bonus();
    }
    g.setColor(GrillMeStyle.CARD_EDGE);
    g.fillRect(PAD + 18, y + 3, inner - 36, 1);
    y += 10;
    int column = labelColumn(g);
    for (Row row : rows()) {
      paintRow(g, row, y, inner, column, color);
      y += sizes.row();
    }
  }

  /** One line of a card: a short label, the move's mark and name, and what it lost. */
  private record Row(String label, String move, String loss, String kind) {}

  /** The width of the widest row label, so moves line up in every card. */
  private static int labelColumn(Graphics2D g) {
    int width = 0;
    for (String label :
        new String[] {
          text("GrillMe.yourMove", "You"),
          text("GrillMe.gameMove", "Game"),
          text("GrillMe.aiMove", "AI")
        }) {
      width =
          Math.max(
              width, g.getFontMetrics(GrillMeStyle.font(label, Font.BOLD, 19)).stringWidth(label));
    }
    return width;
  }

  private void paintRow(Graphics2D g, Row row, int y, int inner, int labelColumn, Color rating) {
    int x = PAD + 18;
    int baseline = y + sizes.below(26, 22);
    g.setFont(GrillMeStyle.font(row.label(), Font.BOLD, 19));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(row.label(), x, baseline);
    int markX = x + labelColumn + 16;
    if ("game".equals(row.kind())) {
      GrillMeStyle.paintCross(g, markX + 7, baseline - 8, 6, 3.4f, GrillMeStyle.MISS);
    } else if ("ai".equals(row.kind())) {
      g.setColor(GrillMeStyle.ACCENT);
      g.setStroke(new BasicStroke(3f));
      g.drawOval(markX + 1, baseline - 14, 12, 12);
    } else {
      g.setColor(rating); // the dot the answer wears on the board
      g.fillOval(markX, baseline - 15, 14, 14);
    }
    g.setFont(GrillMeStyle.font(row.move(), Font.BOLD, 23));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(row.move(), markX + 24, baseline);
    if (row.loss() != null) {
      g.setFont(GrillMeStyle.font(row.loss(), Font.BOLD, 23));
      g.drawString(
          row.loss(), PAD + inner - 18 - g.getFontMetrics().stringWidth(row.loss()), baseline);
    }
  }

  private void paintSummary(Graphics2D g, int inner, long now) {
    GrillSession session = controller.session();
    if (session == null) {
      return;
    }
    int y = HEADER;
    int stars = session.stars();
    for (int i = 0; i < 3; i++) {
      double t = progress(starsAt < 0 ? -1 : starsAt + i * 220L, 460, now);
      boolean earned = i < stars && t > 0;
      double scale = earned ? GrillMeStyle.settle(t) : 1;
      float cx = getWidth() / 2f + (i - 1) * 68;
      float cy = y + 48;
      Graphics2D stone = (Graphics2D) g.create();
      try {
        stone.translate(cx, cy);
        stone.scale(scale, scale);
        if (earned) {
          stone.setComposite(
              AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, t * 3)));
        }
        GrillMeStyle.paintEarnedStone(stone, 0, 0, 26, earned);
      } finally {
        stone.dispose();
      }
    }
    String headline = text("GrillMe.summary.title" + stars, SUMMARY_TITLES[stars]);
    g.setFont(GrillMeStyle.font(headline, Font.BOLD, 32));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(headline, (getWidth() - g.getFontMetrics().stringWidth(headline)) / 2, y + 122);
    int top = summaryTilesTop();
    paintStats(
        g,
        top,
        inner,
        Integer.toString(session.score()),
        Integer.toString(session.bestStreak()),
        1,
        session.solvedFirstTry() + "/" + session.size());
    paintTiles(g, session, inner);
  }

  /** One tile per puzzle: its stone and move number over a band in the colour of how it went. */
  private void paintTiles(Graphics2D g, GrillSession session, int inner) {
    int tile = (inner - (CHIPS - 1) * 8) / CHIPS;
    for (int i = 0; i < session.size(); i++) {
      GrillSession.Entry entry = session.entries().get(i);
      int x = PAD + (i % CHIPS) * (tile + 8);
      int y = summaryChipsTop + (i / CHIPS) * (sizes.tile() + sizes.below(8, 6));
      GrillMeStyle.paintCard(g, x, y, tile, sizes.tile(), GrillMeStyle.CARD);
      g.setColor(GrillMeStyle.outcomeColor(entry.outcome()));
      g.fillRoundRect(x + 10, y + sizes.tile() - sizes.below(12, 8), tile - 20, 5, 5, 5);
      int cy = y + (sizes.tile() - sizes.below(10, 8)) / 2;
      GrillMeStyle.paintStone(g, x + 19, cy, 9, entry.puzzle().black());
      String number = Integer.toString(entry.puzzle().moveNumber());
      g.setFont(GrillMeStyle.font(number, Font.BOLD, 21));
      g.setColor(GrillMeStyle.TEXT);
      FontMetrics metrics = g.getFontMetrics();
      g.drawString(number, x + 33, cy + (metrics.getAscent() - metrics.getDescent()) / 2);
    }
  }

  // ---- texts ----

  private static final String[] SUMMARY_TITLES = {
    "Tough round!", "Keep at it!", "Nice work!", "Outstanding!"
  };

  private List<GrillMeStyle.Run> introRuns() {
    return runs(
        text("GrillMe.intro", "Find better moves than the blunders of this game."),
        GrillMeStyle.TEXT);
  }

  private List<GrillMeStyle.Run> emptyRuns() {
    String message =
        analysing
            ? text("GrillMe.analysing", "The game is being analysed; its blunders appear here.")
            : analysed
                ? text("GrillMe.noBlunders", "No blunders in this game. Nothing to grill you on!")
                : text(
                    "GrillMe.notAnalysed",
                    "This game has not been analysed yet. Analyse it to find its blunders.");
    return runs(message, GrillMeStyle.TEXT);
  }

  private List<GrillMeStyle.Run> noEngineRuns() {
    return runs(
        text("GrillMe.noEngine", "The engine is off. Press Space, then Check again."),
        GrillMeStyle.TEXT);
  }

  /** A short line under the puzzle while answering: the hint, or that a retry scores nothing. */
  private List<GrillMeStyle.Run> answeringRuns() {
    GrillSession session = controller.session();
    if (controller.away()) {
      return List.of();
    }
    if (controller.revealed()) {
      return runs(text("GrillMe.practice", "Practice: no points."), GrillMeStyle.TEXT);
    }
    boolean hinted = session != null && session.current() != null && session.current().hinted();
    return hinted
        ? runs(
            text("GrillMe.hintShown", "The best move is in the box. Half points."),
            GrillMeStyle.ACCENT)
        : List.of();
  }

  static String percent(double value) {
    return (value >= 9.95 ? Long.toString(Math.round(value)) : decimal(value)) + "%";
  }

  static String decimal(double value) {
    return String.format(Locale.ROOT, "%.1f", Math.max(0, value));
  }

  private String sideTitle(GrillPicker.Side side) {
    if (side == GrillPicker.Side.BOTH) {
      return text("GrillMe.side.both", "Both players");
    }
    boolean black = side == GrillPicker.Side.BLACK;
    String label =
        black ? text("GrillMe.side.black", "Black") : text("GrillMe.side.white", "White");
    String name = controller.playerName(black);
    return name.isEmpty() ? label : label + "  ·  " + name;
  }

  private static String count(int count) {
    if (count == 0) {
      return text("GrillMe.count.none", "No blunders");
    }
    return count == 1
        ? text("GrillMe.count.one", "1 blunder")
        : format("GrillMe.count", "{0} blunders", count);
  }

  private String verdictTitle(GrillGrade grade) {
    if (grade == null) {
      return text("GrillMe.verdict.revealed", "The AI move");
    }
    if (grade.gameMove()) {
      return text("GrillMe.verdict.gameMove", "Same as the game");
    }
    switch (grade.verdict()) {
      case PERFECT:
        return text("GrillMe.verdict.perfect", "Perfect!");
      case GREAT:
        return text("GrillMe.verdict.great", "Great move!");
      case GOOD:
        return text("GrillMe.verdict.good", "Good move");
      case BETTER:
        return text("GrillMe.verdict.better", "Closer");
      case MISS:
      default:
        return text("GrillMe.verdict.miss", "Not quite");
    }
  }

  /** The rows of the verdict card: your move, the game's move and, when shown, the AI's. */
  private List<Row> rows() {
    List<Row> rows = new ArrayList<>();
    GrillGrade grade = controller.grade();
    GrillSession session = controller.session();
    GrillPuzzle puzzle = session == null || session.current() == null ? null : controller.puzzle();
    if (puzzle == null) {
      return rows;
    }
    boolean byPoints = grade != null ? grade.byPoints() : controller.decided() && puzzle.hasScore();
    String best = text("GrillMe.best", "Best");
    if (grade != null && !grade.gameMove()) {
      String lost =
          grade.playedBest()
              ? best
              : byPoints ? points(grade.scoreLoss()) : loss(grade.winrateLoss());
      rows.add(new Row(text("GrillMe.yourMove", "You"), grade.move(), lost, "answer"));
    }
    if (!puzzle.gameMove().isEmpty()) { // a fight's later moves have no game move
      rows.add(
          new Row(
              text("GrillMe.gameMove", "Game"),
              puzzle.gameMove(),
              byPoints ? points(puzzle.gameScoreLoss()) : loss(puzzle.gameWinrateLoss()),
              "game"));
    }
    boolean showAi =
        controller.revealed() || (grade != null && grade.verdict().solved() && !grade.playedBest());
    String bestMove = controller.bestMove();
    if (showAi && bestMove != null) {
      rows.add(new Row(text("GrillMe.aiMove", "AI"), bestMove, best, "ai"));
    }
    return rows;
  }

  private static String loss(double value) {
    return value < 0.05 ? "0%" : "−" + percent(value);
  }

  private static String points(double value) {
    return format("GrillMe.pointsShort", "{0} pts", (value < 0.05 ? "" : "−") + decimal(value));
  }

  private static List<GrillMeStyle.Run> runs(String text, Color color) {
    return List.of(new GrillMeStyle.Run(text, color, true));
  }

  static String text(String key, String fallback) {
    try {
      return Lizzie.resourceBundle == null ? fallback : Lizzie.resourceBundle.getString(key);
    } catch (MissingResourceException e) {
      return fallback;
    }
  }

  static String format(String key, String fallback, Object... args) {
    String pattern = text(key, fallback);
    try {
      return new MessageFormat(
              pattern,
              Lizzie.resourceBundle == null ? Locale.ENGLISH : Lizzie.resourceBundle.getLocale())
          .format(args);
    } catch (IllegalArgumentException e) {
      return new MessageFormat(fallback, Locale.ENGLISH).format(args);
    }
  }

  /** A header button: just its drawn icon, on a dark disc under the pointer. */
  private static final class IconButton extends JButton {
    enum Icon {
      CLOSE,
      GEAR
    }

    private final Icon icon;

    IconButton(Icon icon) {
      this.icon = icon;
      setFocusable(false);
      setContentAreaFilled(false);
      setBorderPainted(false);
      setFocusPainted(false);
      setOpaque(false);
      setRolloverEnabled(true);
      setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      Graphics2D g = (Graphics2D) graphics.create();
      try {
        GrillMeStyle.smooth(g);
        boolean hover = getModel().isRollover();
        boolean pressed = getModel().isArmed() && getModel().isPressed();
        int size = Math.min(getWidth(), getHeight());
        if (hover || pressed) {
          g.setColor(pressed ? GrillMeStyle.CARD_PRESSED : GrillMeStyle.CARD);
          g.fillOval(0, 0, size - 1, size - 1);
        }
        float c = (size - 1) / 2f;
        Color ink = hover ? GrillMeStyle.TEXT : GrillMeStyle.MUTED;
        if (icon == Icon.CLOSE) {
          GrillMeStyle.paintCross(g, c, c, size * 0.17f, 3f, ink);
        } else {
          GrillMeStyle.paintGear(g, c, c, size * 0.3f, ink);
        }
      } finally {
        g.dispose();
      }
    }
  }
}
