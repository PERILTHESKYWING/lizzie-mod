package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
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
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Random;
import java.util.function.LongSupplier;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Grill Me, docked right of the board while reviewing a game: pick whose blunders to try, then for
 * each one find a better move than the game's. Shows the puzzle, the check of the answer, its
 * rating with the points earned, the streak and, at the end, the results. Its buttons never take
 * keyboard focus, so the board keeps its shortcuts.
 */
public final class GrillMePanel extends JPanel {
  static final int WIDTH = 360;
  private static final int PAD = 20;
  private static final int GAP = 12;
  private static final int ARC = 12;
  private static final int CHIPS = 4;
  private static final int CHIP_HEIGHT = 52;
  private static final long POP_MILLIS = 420;
  private static final long COUNT_MILLIS = 650;
  private static final long SLIDE_MILLIS = 240;
  private static final long CONFETTI_MILLIS = 1100;
  private static final int ROW_HEIGHT = 34;
  private static final int BONUS_HEIGHT = 30;
  private static final int HEADER = PAD + 34 + 12;
  private static final int TILE = 70;
  private static final int CARD = 72;
  private static final int PROMPT_HEIGHT = 16 + 28 + 8 + ROW_HEIGHT + 8;
  private static final long STAR_MILLIS = 900;

  private final GrillMeController controller;
  private final LongSupplier clock;
  private final JButton closeButton = new CloseButton();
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
  private final CoachClawd clawd;
  private final Timer tickTimer;
  private final Timer animationTimer;
  private final List<Particle> particles = new ArrayList<>();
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
  private int shownScore;
  private int scoreFrom;
  private int scoreTo;
  private long scoreAt = -1;
  private long popAt = -1;
  private long slideAt = -1;
  private long confettiAt = -1;
  private long starsAt = -1;
  private GrillSession.Award seenAward;
  private GrillClawdCues.Moment clawdMoment;
  private java.awt.image.BufferedImage surfaceTexture;
  private java.awt.image.BufferedImage surface;
  private int seenIndex = -1;

  /** Section bounds from the last layout, shared by painting. */
  private int promptTop;

  private int promptHeight;
  private int statusTop;
  private int statusHeight;
  private int setupChoicesTop;
  private int summaryChipsTop;

  GrillMePanel(GrillMeController controller) {
    this(controller, System::currentTimeMillis, new ClawdSetting(() -> null));
  }

  GrillMePanel(GrillMeController controller, LongSupplier clock, ClawdSetting clawdSetting) {
    super(null);
    this.controller = controller;
    this.clock = clock;
    clawd = new CoachClawd(clawdSetting, this::clawdTurnedOff, clock);
    setOpaque(true);
    setBackground(GrillMeStyle.BACKGROUND);
    setVisible(false);
    tickTimer = new Timer(100, event -> tick());
    animationTimer = new Timer(16, event -> animate());
    closeButton.addActionListener(event -> act(controller::close));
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
    for (JButton button :
        new JButton[] {
          closeButton,
          blackCard,
          whiteCard,
          bothCard,
          analyseButton,
          primaryButton,
          leftButton,
          rightButton,
          quietButton,
          backButton,
          endButton
        }) {
      add(button);
    }
    add(clawd);
  }

  /** The panel of the main window. */
  static GrillMePanel live(
      LizzieFrame frame,
      java.util.function.Supplier<featurecat.lizzie.rules.Board> board,
      java.util.function.Supplier<featurecat.lizzie.analysis.Leelaz> engine,
      java.util.function.Supplier<featurecat.lizzie.Config> config) {
    return new GrillMePanel(
        new GrillMeController(new LiveGrillMeHost(frame, board, engine, config)),
        System::currentTimeMillis,
        new ClawdSetting(config));
  }

  GrillMeController controller() {
    return controller;
  }

  /** Opens Grill Me on the choice of player. */
  void open() {
    if (!controller.open()) {
      return;
    }
    refreshSetup(true);
    sync();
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
    }
    GrillSession session = controller.session();
    long now = clock.getAsLong();
    if (session != null && session.index() != seenIndex && controller.ownsBoard()) {
      seenIndex = session.index();
      slideAt = now;
      popAt = -1;
      particles.clear();
    }
    GrillSession.Award award = controller.award();
    if (award != null && award != seenAward) {
      seenAward = award;
      popAt = now;
      if (award.total() > 0) {
        scoreFrom = shownScore;
        scoreTo = session.score();
        scoreAt = now;
      }
      if (award.firstTry() && award.grade().verdict() == GrillVerdict.PERFECT) {
        confettiAt = now;
        launchConfetti();
      }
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

  /** Clawd stands in the header and reacts to the answers. */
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
    clawd.show(
        GrillClawdCues.mood(moment),
        GrillClawdCues.reaction(clawdMoment, moment),
        GrillClawdCues.mark(moment));
    clawdMoment = moment;
    clawd.setVisible(clawd.wanted());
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
        + (controller.ownsBoard() && controller.bestKnown())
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
        || within(confettiAt, CONFETTI_MILLIS, now)
        || within(starsAt, STAR_MILLIS, now);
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
      particles.clear();
    }
    repaint();
  }

  private void launchConfetti() {
    particles.clear();
    Color[] colors = {
      GrillMeStyle.FLAME, GrillMeStyle.FLAME_HOT, GrillMeStyle.PERFECT, GrillMeStyle.GREAT
    };
    for (int i = 0; i < 14; i++) {
      double angle = -Math.PI / 2 + (random.nextDouble() - 0.2) * Math.PI * 0.9;
      double speed = 90 + random.nextDouble() * 90;
      particles.add(
          new Particle(
              Math.cos(angle) * speed,
              Math.sin(angle) * speed,
              colors[i % colors.length],
              random.nextDouble() * Math.PI,
              3 + random.nextInt(4)));
    }
  }

  private record Particle(double vx, double vy, Color color, double spin, int size) {}

  // ---- buttons ----

  private void configureButtons() {
    GrillMeController.Phase phase = controller.phase();
    GrillSession session = controller.session();
    boolean setup = phase == GrillMeController.Phase.SETUP;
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
    primaryButton.setVisible(false);
    leftButton.setVisible(false);
    rightButton.setVisible(false);
    quietButton.setVisible(false);
    backButton.setVisible(false);
    endButton.setVisible(controller.ownsBoard());
    endButton.setText(text("GrillMe.end", "End round"));
    closeButton.setToolTipText(text("GrillMe.close", "Close"));
    String reveal = text("GrillMe.showAnswer", "Show answer");
    String tryAgain = text("GrillMe.tryAgain", "Try again");
    String skip = text("GrillMe.skip", "Skip");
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
        quiet(skip, controller::skip);
        break;
      case JUDGED:
        boolean last = session != null && session.index() >= session.size() - 1;
        primary(
            last ? text("GrillMe.results", "See results") : text("GrillMe.next", "Next"),
            controller::next);
        if (controller.revealed()) {
          two(tryAgain, controller::retry, null, null);
        } else {
          two(tryAgain, controller::retry, reveal, controller::reveal);
          rightButton.setEnabled(controller.bestKnown());
        }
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
    backButton.setVisible(controller.ownsBoard() && controller.away());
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
    int width = getWidth();
    int inner = width - PAD * 2;
    closeButton.setBounds(width - PAD - 30, PAD - 2, 30, 30);
    // Clawd stands on the header line, just left of the close button; its signs use the room
    // between it and the title.
    clawd.setBounds(
        width - PAD - 30 - 12 - CoachClawd.ART_RIGHT,
        PAD + 30 - CoachClawd.HEIGHT,
        CoachClawd.WIDTH,
        CoachClawd.HEIGHT);
    GrillMeController.Phase phase = controller.phase();
    Graphics2D g = (Graphics2D) getGraphicsForMeasure();
    try {
      int y;
      if (phase == GrillMeController.Phase.SETUP) {
        y = HEADER;
        y += paragraphHeight(g, introRuns(), 16, inner, 23) + 20;
        y += 24;
        setupChoicesTop = y;
        for (GrillChoiceCard choice : new GrillChoiceCard[] {blackCard, whiteCard, bothCard}) {
          choice.setBounds(PAD, y, inner, CARD);
          y += CARD + 10;
        }
        if (analyseButton.isVisible()) {
          y += paragraphHeight(g, emptyRuns(), 15, inner, 21) + 12;
          analyseButton.setBounds(PAD, y, inner, 48);
        }
        return;
      }
      if (phase == GrillMeController.Phase.SUMMARY) {
        y = summaryTilesTop() + TILE + 16;
        summaryChipsTop = y;
        GrillSession session = controller.session();
        int rows = session == null ? 0 : (session.size() + CHIPS - 1) / CHIPS;
        y += rows * (CHIP_HEIGHT + 6) + 10;
        placeButtons(y, inner);
        return;
      }
      y = HEADER + 18 + 12 + TILE + 14;
      promptTop = y;
      promptHeight = PROMPT_HEIGHT;
      y += promptHeight + GAP;
      statusTop = y;
      statusHeight = statusHeight(g, inner);
      y += statusHeight;
      if (backButton.isVisible()) {
        backButton.setBounds(PAD, y, inner, 44);
        y += 44 + GAP;
      } else if (statusHeight > 0) {
        y += GAP;
      }
      placeButtons(y, inner);
    } finally {
      g.dispose();
    }
  }

  private static int summaryTilesTop() {
    return HEADER + 76 + 40 + 14;
  }

  private int placeButtons(int y, int inner) {
    if (primaryButton.isVisible()) {
      primaryButton.setBounds(PAD, y, inner, 50);
      y += 50 + 8;
    }
    if (leftButton.isVisible() && rightButton.isVisible()) {
      int half = (inner - 8) / 2;
      leftButton.setBounds(PAD, y, half, 46);
      rightButton.setBounds(PAD + inner - half, y, half, 46);
      y += 46 + 8;
    } else if (leftButton.isVisible()) {
      leftButton.setBounds(PAD, y, inner, 46);
      y += 46 + 8;
    }
    if (quietButton.isVisible() && endButton.isVisible()) {
      int half = (inner - 8) / 2;
      quietButton.setBounds(PAD, y, half, 40);
      endButton.setBounds(PAD + inner - half, y, half, 40);
      y += 40 + 8;
    } else if (quietButton.isVisible() || endButton.isVisible()) {
      (quietButton.isVisible() ? quietButton : endButton).setBounds(PAD, y, inner, 40);
      y += 40 + 8;
    }
    return y;
  }

  private Graphics getGraphicsForMeasure() {
    Graphics graphics = getGraphics();
    if (graphics == null) {
      graphics =
          new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB)
              .createGraphics();
    }
    GrillMeStyle.smooth((Graphics2D) graphics);
    return graphics;
  }

  private static int paragraphHeight(
      Graphics2D g, List<GrillMeStyle.Run> runs, int size, int width, int lineHeight) {
    return GrillMeStyle.wrap(g, runs, size, width).size() * lineHeight;
  }

  private int statusHeight(Graphics2D g, int inner) {
    switch (controller.phase()) {
      case ANSWERING:
        return paragraphHeight(g, answeringRuns(), 16, inner, 23);
      case CHECKING:
        return 12 + 30;
      case JUDGED:
        return verdictCardHeight();
      case NO_ENGINE:
        return 16 + paragraphHeight(g, noEngineRuns(), 16, inner - 32, 23) + 14;
      default:
        return 0;
    }
  }

  private int verdictCardHeight() {
    GrillSession.Award award = controller.award();
    int height = 18 + 44 + 4;
    if (award != null && award.firstTry() && award.streakBonus() > 0) {
      height += BONUS_HEIGHT;
    }
    return height + 6 + rows().size() * ROW_HEIGHT + 10;
  }

  // ---- painting ----

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      g.setComposite(AlphaComposite.Src);
      g.setColor(GrillMeStyle.BACKGROUND);
      g.fillRect(0, 0, getWidth(), getHeight());
      g.setComposite(AlphaComposite.SrcOver);
      java.awt.image.BufferedImage wood = surface();
      if (wood != null) {
        g.drawImage(wood, 0, 0, null);
      }
      g.setColor(GrillMeStyle.LINE);
      g.fillRect(0, 0, 1, getHeight());
      GrillMeStyle.smooth(g);
      long now = clock.getAsLong();
      int inner = getWidth() - PAD * 2;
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

  /** The theme's board wood under a dark tint, rebuilt when the theme or the size changes. */
  private java.awt.image.BufferedImage surface() {
    java.awt.image.BufferedImage texture = controller.boardTexture();
    if (texture == null || getWidth() <= 0 || getHeight() <= 0) {
      return null;
    }
    if (texture != surfaceTexture
        || surface == null
        || surface.getWidth() != getWidth()
        || surface.getHeight() != getHeight()) {
      surfaceTexture = texture;
      surface = GrillMeStyle.surface(texture, getWidth(), getHeight());
    }
    return surface;
  }

  private void paintHeader(Graphics2D g) {
    GrillMeStyle.paintFlame(g, PAD + 12, PAD + 27, 26);
    String title = text("GrillMe.title", "Grill Me");
    g.setFont(GrillMeStyle.font(title, Font.BOLD, 22));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(title, PAD + 32, PAD + 24);
  }

  private void paintSetup(Graphics2D g, int inner) {
    paintHeader(g);
    GrillMeStyle.paintLines(
        g, GrillMeStyle.wrap(g, introRuns(), 16, inner), 16, PAD, HEADER + 17, 23);
    String choose = text("GrillMe.choose", "Whose blunders?");
    g.setFont(GrillMeStyle.font(choose, Font.BOLD, 15));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(choose, PAD, setupChoicesTop - 10);
    if (analyseButton.isVisible() || (blunders.isEmpty() && analysing)) {
      int top = setupChoicesTop + 3 * (CARD + 10) + 16;
      GrillMeStyle.paintLines(g, GrillMeStyle.wrap(g, emptyRuns(), 15, inner), 15, PAD, top, 21);
    }
  }

  private void paintRound(Graphics2D g, int inner, long now) {
    GrillSession session = controller.session();
    if (session == null) {
      return;
    }
    paintHeader(g);
    paintProgress(g, session, HEADER, inner);
    paintStats(g, session, HEADER + 18 + 12, inner);
    double slide = GrillMeStyle.easeOut(progress(slideAt, SLIDE_MILLIS, now));
    Graphics2D card = (Graphics2D) g.create();
    try {
      card.setComposite(
          AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0.05, slide)));
      card.translate(0, (1 - slide) * 10);
      paintPrompt(card, session, inner);
    } finally {
      card.dispose();
    }
    switch (controller.phase()) {
      case ANSWERING:
        GrillMeStyle.paintLines(
            g, GrillMeStyle.wrap(g, answeringRuns(), 16, inner), 16, PAD, statusTop + 17, 23);
        break;
      case CHECKING:
        paintChecking(g, inner);
        break;
      case JUDGED:
        paintVerdict(g, inner, now);
        break;
      case NO_ENGINE:
        paintNotice(g, inner);
        break;
      default:
        break;
    }
  }

  private void paintProgress(Graphics2D g, GrillSession session, int y, int inner) {
    String count = (Math.min(session.index() + 1, session.size())) + " / " + session.size();
    g.setFont(GrillMeStyle.font(count, Font.BOLD, 15));
    FontMetrics metrics = g.getFontMetrics();
    int countWidth = metrics.stringWidth(count);
    g.setColor(GrillMeStyle.BODY);
    g.drawString(count, PAD + inner - countWidth, y + 14);
    int available = inner - countWidth - 14;
    int n = session.size();
    int step = Math.max(6, Math.min(20, available / Math.max(1, n)));
    int dot = Math.max(5, Math.min(11, step - 6));
    for (int i = 0; i < n; i++) {
      GrillSession.Entry entry = session.entries().get(i);
      int cx = PAD + i * step + dot / 2 + 2;
      int cy = y + 9;
      if (i == session.index() && controller.ownsBoard()) {
        g.setColor(GrillMeStyle.FLAME);
        g.fillOval(cx - dot / 2 - 2, cy - dot / 2 - 2, dot + 4, dot + 4);
      } else if (entry.outcome() == GrillSession.Outcome.PENDING) {
        g.setColor(GrillMeStyle.FAINT);
        g.setStroke(new BasicStroke(1.5f));
        g.drawOval(cx - dot / 2, cy - dot / 2, dot - 1, dot - 1);
      } else {
        g.setColor(GrillMeStyle.outcomeColor(entry.outcome()));
        g.fillOval(cx - dot / 2, cy - dot / 2, dot, dot);
      }
    }
  }

  private void paintStats(Graphics2D g, GrillSession session, int y, int inner) {
    int tile = (inner - 16) / 3;
    paintTile(g, PAD, y, tile, text("GrillMe.score", "Score"), Integer.toString(shownScore), null);
    int streak = session.streak();
    paintTile(
        g,
        PAD + tile + 8,
        y,
        tile,
        text("GrillMe.streak", "Streak"),
        Integer.toString(streak),
        streak > 0 ? (streak >= 2 ? GrillMeStyle.FLAME_HOT : GrillMeStyle.TEXT) : null);
    paintTile(
        g,
        PAD + (tile + 8) * 2,
        y,
        tile,
        text("GrillMe.solved", "Solved"),
        session.solvedFirstTry() + "/" + session.size(),
        null);
  }

  /** A stat tile; a {@code flame} colour puts the streak flame before the value in that colour. */
  private static void paintTile(
      Graphics2D g, int x, int y, int width, String label, String value, Color flame) {
    g.setColor(GrillMeStyle.SURFACE);
    g.fillRoundRect(x, y, width, TILE, ARC, ARC);
    g.setColor(GrillMeStyle.LINE);
    g.drawRoundRect(x, y, width - 1, TILE - 1, ARC, ARC);
    int labelSize = 14;
    Font labelFont = GrillMeStyle.font(label, Font.PLAIN, labelSize);
    while (labelSize > 12 && g.getFontMetrics(labelFont).stringWidth(label) > width - 20) {
      labelFont = GrillMeStyle.font(label, Font.PLAIN, --labelSize);
    }
    g.setFont(labelFont);
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(GrillChoiceCard.fit(label, g.getFontMetrics(), width - 20), x + 10, y + 22);
    int valueX = x + 10;
    if (flame != null) {
      GrillMeStyle.paintFlame(g, x + 20, y + 58, 22);
      valueX = x + 36;
    }
    g.setFont(GrillMeStyle.font(value, Font.BOLD, 26));
    g.setColor(flame != null ? flame : GrillMeStyle.TEXT);
    g.drawString(value, valueX, y + 56);
  }

  private void paintPrompt(Graphics2D g, GrillSession session, int inner) {
    GrillSession.Entry entry = session.current();
    if (entry == null) {
      return;
    }
    GrillPuzzle puzzle = entry.puzzle();
    int top = promptTop;
    g.setColor(GrillMeStyle.SURFACE);
    g.fillRoundRect(PAD, top, inner, promptHeight, ARC, ARC);
    g.setColor(GrillMeStyle.LINE);
    g.drawRoundRect(PAD, top, inner - 1, promptHeight - 1, ARC, ARC);
    int x = PAD + 16;
    int rowY = top + 16;
    GrillMeStyle.paintStone(g, x + 12, rowY + 13, 12, puzzle.black());
    String toPlay =
        puzzle.black()
            ? text("GrillMe.toPlay.black", "Black to play")
            : text("GrillMe.toPlay.white", "White to play");
    g.setFont(GrillMeStyle.font(toPlay, Font.BOLD, 20));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(toPlay, x + 32, rowY + 20);
    String move = format("GrillMe.moveNumber", "Move {0}", puzzle.moveNumber());
    g.setFont(GrillMeStyle.font(move, Font.PLAIN, 15));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(move, PAD + inner - 16 - g.getFontMetrics().stringWidth(move), rowY + 19);
    boolean byPoints = controller.decided() && puzzle.hasScore();
    paintRow(
        g,
        new Row(
            text("GrillMe.gameMove", "Game"),
            puzzle.gameMove(),
            byPoints ? points(puzzle.gameScoreLoss()) : loss(puzzle.gameWinrateLoss()),
            "game",
            GrillBoardMarks.GAME_MOVE,
            GrillMeStyle.MISS),
        rowY + 28 + 8,
        inner,
        labelColumn(g));
  }

  private void paintChecking(Graphics2D g, int inner) {
    int y = statusTop + 2;
    double done =
        featurecat.lizzie.training.GrillCheck.progress(controller.visits(), controller.target());
    g.setColor(GrillMeStyle.SURFACE);
    g.fillRoundRect(PAD, y, inner, 10, 10, 10);
    g.setColor(GrillMeStyle.FLAME);
    g.fillRoundRect(PAD, y, (int) Math.round(inner * Math.max(0.04, done)), 10, 10, 10);
    String label = text("GrillMe.checking", "Checking…");
    g.setFont(GrillMeStyle.font(label, Font.BOLD, 16));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(label, PAD, y + 10 + 24);
    String detail =
        format("GrillMe.visits", "{0} / {1} visits", controller.visits(), controller.target());
    g.setFont(GrillMeStyle.font(detail, Font.PLAIN, 15));
    g.setColor(GrillMeStyle.BODY);
    g.drawString(detail, PAD + inner - g.getFontMetrics().stringWidth(detail), y + 10 + 24);
  }

  private void paintNotice(Graphics2D g, int inner) {
    g.setColor(GrillMeStyle.alpha(GrillMeStyle.BETTER, 30));
    g.fillRoundRect(PAD, statusTop, inner, statusHeight, ARC, ARC);
    g.setColor(GrillMeStyle.alpha(GrillMeStyle.BETTER, 130));
    g.drawRoundRect(PAD, statusTop, inner - 1, statusHeight - 1, ARC, ARC);
    GrillMeStyle.paintLines(
        g,
        GrillMeStyle.wrap(g, noEngineRuns(), 16, inner - 32),
        16,
        PAD + 16,
        statusTop + 16 + 16,
        23);
  }

  private void paintVerdict(Graphics2D g, int inner, long now) {
    GrillGrade grade = controller.grade();
    GrillSession.Award award = controller.award();
    Color color =
        grade == null
            ? GrillBoardMarks.AI_MOVE
            : GrillMeStyle.verdictColor(grade.verdict(), grade.gameMove());
    int top = statusTop;
    g.setColor(GrillMeStyle.SURFACE);
    g.fillRoundRect(PAD, top, inner, statusHeight, ARC, ARC);
    g.setColor(GrillMeStyle.alpha(color, 26));
    g.fillRoundRect(PAD, top, inner, statusHeight, ARC, ARC);
    g.setColor(GrillMeStyle.alpha(color, 130));
    g.drawRoundRect(PAD, top, inner - 1, statusHeight - 1, ARC, ARC);
    int cx = PAD + 18 + 22;
    int cy = top + 18 + 22;
    paintConfetti(g, inner, cx, cy, now);
    double pop = GrillMeStyle.popScale(progress(popAt, POP_MILLIS, now));
    Graphics2D badge = (Graphics2D) g.create();
    try {
      badge.translate(cx, cy);
      badge.scale(pop, pop);
      if (grade != null) {
        GrillMeStyle.paintVerdictIcon(badge, grade.verdict(), grade.gameMove(), 0, 0, 22);
      } else {
        badge.setColor(GrillBoardMarks.AI_MOVE);
        badge.fillOval(-22, -22, 44, 44);
        badge.setColor(new Color(0x0b, 0x26, 0x22));
        badge.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        FontMetrics m = badge.getFontMetrics();
        badge.drawString("AI", -m.stringWidth("AI") / 2, (m.getAscent() - m.getDescent()) / 2);
      }
    } finally {
      badge.dispose();
    }
    String title = verdictTitle(grade);
    int textX = cx + 22 + 12;
    boolean scored = award != null && award.firstTry();
    int pillWidth = 0;
    if (scored && award.total() > 0) {
      String total = "+" + award.total();
      g.setFont(GrillMeStyle.font(total, Font.BOLD, 22));
      pillWidth = g.getFontMetrics().stringWidth(total) + 24;
      int px = PAD + inner - 16 - pillWidth;
      int py = cy - 19;
      g.setColor(GrillMeStyle.alpha(color, 56));
      g.fillRoundRect(px, py, pillWidth, 38, ARC, ARC);
      g.setColor(color);
      g.drawString(total, px + 12, py + 28);
    }
    Graphics2D titleG = (Graphics2D) g.create();
    try {
      float alpha = (float) Math.min(1, progress(popAt, POP_MILLIS, now) * 2.2);
      titleG.setComposite(
          AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.05f, alpha)));
      int room = PAD + inner - 16 - pillWidth - (pillWidth > 0 ? 12 : 0) - textX;
      int size = 22;
      Font font = GrillMeStyle.font(title, Font.BOLD, size);
      while (size > 17 && titleG.getFontMetrics(font).stringWidth(title) > room) {
        font = GrillMeStyle.font(title, Font.BOLD, --size);
      }
      titleG.setFont(font);
      titleG.setColor(color);
      titleG.drawString(GrillChoiceCard.fit(title, titleG.getFontMetrics(), room), textX, cy + 8);
    } finally {
      titleG.dispose();
    }
    int y = top + 18 + 44 + 4;
    if (scored && award.streakBonus() > 0) {
      String bonus = "+" + award.streakBonus();
      GrillMeStyle.paintFlame(g, PAD + 16 + 9, y + 24, 20);
      g.setFont(GrillMeStyle.font(bonus, Font.BOLD, 18));
      g.setColor(GrillMeStyle.FLAME_HOT);
      g.drawString(bonus, PAD + 16 + 24, y + 22);
      y += BONUS_HEIGHT;
    }
    y += 6;
    int column = labelColumn(g);
    for (Row row : rows()) {
      paintRow(g, row, y, inner, column);
      y += ROW_HEIGHT;
    }
  }

  /** A short burst inside the verdict card after a first-try perfect, under its text. */
  private void paintConfetti(Graphics2D g, int inner, int cx, int cy, long now) {
    if (particles.isEmpty() || !within(confettiAt, CONFETTI_MILLIS, now)) {
      return;
    }
    double t = (now - confettiAt) / 1000.0;
    float fade = (float) Math.max(0, 1 - (now - confettiAt) / (double) CONFETTI_MILLIS);
    Graphics2D confetti = (Graphics2D) g.create();
    try {
      confetti.clip(
          new java.awt.geom.RoundRectangle2D.Float(PAD, statusTop, inner, statusHeight, ARC, ARC));
      confetti.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, fade * 0.85f));
      for (Particle p : particles) {
        Graphics2D piece = (Graphics2D) confetti.create();
        piece.translate(cx + p.vx() * t, cy + p.vy() * t + 200 * t * t);
        piece.rotate(p.spin() + t * 4);
        piece.setColor(p.color());
        piece.fillRoundRect(-p.size(), -p.size() / 2, p.size() * 2, p.size(), 2, 2);
        piece.dispose();
      }
    } finally {
      confetti.dispose();
    }
  }

  /** One line of a card: a short label, the move's mark and name, and what it lost. */
  private record Row(
      String label, String move, String loss, String kind, Color mark, Color lossColor) {}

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
              width, g.getFontMetrics(GrillMeStyle.font(label, Font.PLAIN, 16)).stringWidth(label));
    }
    return width;
  }

  private void paintRow(Graphics2D g, Row row, int y, int inner, int labelColumn) {
    int x = PAD + 16;
    int baseline = y + 23;
    g.setFont(GrillMeStyle.font(row.label(), Font.PLAIN, 16));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(row.label(), x, baseline);
    int markX = x + labelColumn + 16;
    if ("game".equals(row.kind())) {
      g.setColor(row.mark());
      g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g.drawLine(markX + 1, baseline - 13, markX + 11, baseline - 3);
      g.drawLine(markX + 1, baseline - 3, markX + 11, baseline - 13);
    } else {
      g.setColor(row.mark());
      g.fillOval(markX, baseline - 14, 13, 13);
    }
    g.setFont(GrillMeStyle.font(row.move(), Font.BOLD, 19));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(row.move(), markX + 22, baseline);
    if (row.loss() != null) {
      g.setFont(GrillMeStyle.font(row.loss(), Font.BOLD, 19));
      g.setColor(row.lossColor());
      g.drawString(
          row.loss(), PAD + inner - 16 - g.getFontMetrics().stringWidth(row.loss()), baseline);
    }
  }

  private void paintSummary(Graphics2D g, int inner, long now) {
    GrillSession session = controller.session();
    if (session == null) {
      return;
    }
    paintHeader(g);
    int y = HEADER;
    int stars = session.stars();
    for (int i = 0; i < 3; i++) {
      double t = progress(starsAt < 0 ? -1 : starsAt + i * 180L, 420, now);
      double scale = i < stars ? GrillMeStyle.popScale(t) : 1;
      float cx = getWidth() / 2f + (i - 1) * 66;
      float cy = y + 36 - (i == 1 ? 6 : 0);
      Graphics2D star = (Graphics2D) g.create();
      try {
        star.translate(cx, cy);
        star.scale(Math.max(0.01, scale), Math.max(0.01, scale));
        GrillMeStyle.paintStar(star, 0, 0, i == 1 ? 30 : 24, i < stars && t > 0);
      } finally {
        star.dispose();
      }
    }
    String headline = text("GrillMe.summary.title" + stars, SUMMARY_TITLES[stars]);
    g.setFont(GrillMeStyle.font(headline, Font.BOLD, 26));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(
        headline, (getWidth() - g.getFontMetrics().stringWidth(headline)) / 2, y + 76 + 28);
    int top = summaryTilesTop();
    int tile = (inner - 16) / 3;
    paintTile(
        g, PAD, top, tile, text("GrillMe.score", "Score"), Integer.toString(session.score()), null);
    paintTile(
        g,
        PAD + tile + 8,
        top,
        tile,
        text("GrillMe.bestStreak", "Best streak"),
        Integer.toString(session.bestStreak()),
        session.bestStreak() >= 2 ? GrillMeStyle.FLAME_HOT : null);
    paintTile(
        g,
        PAD + (tile + 8) * 2,
        top,
        tile,
        text("GrillMe.solved", "Solved"),
        session.solvedFirstTry() + "/" + session.size(),
        null);
    paintChips(g, session, inner);
  }

  private void paintChips(Graphics2D g, GrillSession session, int inner) {
    int chip = (inner - (CHIPS - 1) * 6) / CHIPS;
    for (int i = 0; i < session.size(); i++) {
      GrillSession.Entry entry = session.entries().get(i);
      int x = PAD + (i % CHIPS) * (chip + 6);
      int y = summaryChipsTop + (i / CHIPS) * (CHIP_HEIGHT + 6);
      Color color = GrillMeStyle.outcomeColor(entry.outcome());
      g.setColor(GrillMeStyle.SURFACE);
      g.fillRoundRect(x, y, chip, CHIP_HEIGHT, 10, 10);
      g.setColor(GrillMeStyle.alpha(color, 160));
      g.drawRoundRect(x, y, chip - 1, CHIP_HEIGHT - 1, 10, 10);
      GrillMeStyle.paintStone(g, x + 15, y + 18, 7, entry.puzzle().black());
      String number = Integer.toString(entry.puzzle().moveNumber());
      g.setFont(GrillMeStyle.font(number, Font.BOLD, 16));
      g.setColor(GrillMeStyle.TEXT);
      g.drawString(number, x + 28, y + 24);
      String label = outcomeLabel(entry.outcome());
      g.setFont(GrillMeStyle.font(label, Font.PLAIN, 14));
      g.setColor(color);
      g.drawString(GrillChoiceCard.fit(label, g.getFontMetrics(), chip - 16), x + 8, y + 45);
    }
  }

  // ---- texts ----

  private static final String[] SUMMARY_TITLES = {
    "Tough round!", "Keep at it!", "Nice work!", "Outstanding!"
  };

  private List<GrillMeStyle.Run> introRuns() {
    return runs(
        text("GrillMe.intro", "Find better moves than the blunders of this game."),
        GrillMeStyle.BODY);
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
    return runs(message, GrillMeStyle.BODY);
  }

  private List<GrillMeStyle.Run> noEngineRuns() {
    return runs(
        text("GrillMe.noEngine", "The engine is off. Press Space, then Check again."),
        GrillMeStyle.BETTER);
  }

  /** A short line under the puzzle while answering: the hint, or that a retry scores nothing. */
  private List<GrillMeStyle.Run> answeringRuns() {
    GrillSession session = controller.session();
    if (controller.away()) {
      return List.of();
    }
    if (controller.revealed()) {
      return runs(text("GrillMe.practice", "Practice: no points."), GrillMeStyle.BODY);
    }
    boolean hinted = session != null && session.current() != null && session.current().hinted();
    return hinted
        ? runs(
            text("GrillMe.hintShown", "The best move is in the box. Half points."),
            GrillBoardMarks.AI_MOVE)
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
    GrillPuzzle puzzle =
        session == null || session.current() == null ? null : session.current().puzzle();
    if (puzzle == null) {
      return rows;
    }
    boolean byPoints = grade != null ? grade.byPoints() : controller.decided() && puzzle.hasScore();
    String best = text("GrillMe.best", "Best");
    if (grade != null && !grade.gameMove()) {
      Color color = GrillMeStyle.verdictColor(grade.verdict(), false);
      String lost =
          grade.playedBest()
              ? best
              : byPoints ? points(grade.scoreLoss()) : loss(grade.winrateLoss());
      rows.add(
          new Row(text("GrillMe.yourMove", "You"), grade.move(), lost, "answer", color, color));
    }
    rows.add(
        new Row(
            text("GrillMe.gameMove", "Game"),
            puzzle.gameMove(),
            byPoints ? points(puzzle.gameScoreLoss()) : loss(puzzle.gameWinrateLoss()),
            "game",
            GrillBoardMarks.GAME_MOVE,
            GrillMeStyle.MISS));
    boolean showAi =
        controller.revealed() || (grade != null && grade.verdict().solved() && !grade.playedBest());
    String bestMove = controller.bestMove();
    if (showAi && bestMove != null) {
      rows.add(
          new Row(
              text("GrillMe.aiMove", "AI"),
              bestMove,
              best,
              "ai",
              GrillBoardMarks.AI_MOVE,
              GrillBoardMarks.AI_MOVE));
    }
    return rows;
  }

  private static String loss(double value) {
    return value < 0.05 ? "0%" : "−" + percent(value);
  }

  private static String points(double value) {
    return format("GrillMe.pointsShort", "{0} pts", (value < 0.05 ? "" : "−") + decimal(value));
  }

  private static String hex(Color color) {
    return String.format(
        Locale.ROOT, "#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
  }

  private String outcomeLabel(GrillSession.Outcome outcome) {
    switch (outcome) {
      case SOLVED:
        return text("GrillMe.outcome.solved", "Solved");
      case SOLVED_ON_RETRY:
        return text("GrillMe.outcome.retry", "On retry");
      case PARTIAL:
        return text("GrillMe.outcome.partial", "Closer");
      case MISSED:
        return text("GrillMe.outcome.missed", "Missed");
      case SKIPPED:
      default:
        return text("GrillMe.outcome.skipped", "Skipped");
    }
  }

  private static List<GrillMeStyle.Run> runs(String text, Color color) {
    return List.of(new GrillMeStyle.Run(text, color, false));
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

  /** A small round close button at the top right. */
  private static final class CloseButton extends JButton {
    CloseButton() {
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
        if (hover) {
          g.setColor(GrillMeStyle.RAISED);
          g.fillOval(0, 0, getWidth() - 1, getHeight() - 1);
        }
        g.setColor(hover ? GrillMeStyle.TEXT : GrillMeStyle.MUTED);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int c = getWidth() / 2;
        int a = 5;
        g.drawLine(c - a, c - a, c + a, c + a);
        g.drawLine(c - a, c + a, c + a, c - a);
      } finally {
        g.dispose();
      }
    }
  }
}
