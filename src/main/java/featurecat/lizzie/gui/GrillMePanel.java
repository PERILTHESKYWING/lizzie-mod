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
import java.awt.GradientPaint;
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
  private static final long POP_MILLIS = 420;
  private static final long COUNT_MILLIS = 650;
  private static final long PULSE_MILLIS = 520;
  private static final long SLIDE_MILLIS = 240;
  private static final long CONFETTI_MILLIS = 950;
  private static final long STAR_MILLIS = 900;

  private final GrillMeController controller;
  private final LongSupplier clock;
  private final JButton closeButton = new CloseButton();
  private final GrillChoiceCard blackCard = new GrillChoiceCard(GrillChoiceCard.Stones.BLACK);
  private final GrillChoiceCard whiteCard = new GrillChoiceCard(GrillChoiceCard.Stones.WHITE);
  private final GrillChoiceCard bothCard = new GrillChoiceCard(GrillChoiceCard.Stones.BOTH);
  private final CoachButton analyseButton = CoachButton.primary();
  private final CoachButton primaryButton = CoachButton.primary();
  private final CoachButton leftButton = CoachButton.secondary();
  private final CoachButton rightButton = CoachButton.secondary();
  private final CoachButton quietButton = CoachButton.quiet();
  private final CoachButton backButton = CoachButton.accent();
  private final CoachButton endButton = CoachButton.quiet();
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
  private long pulseAt = -1;
  private long slideAt = -1;
  private long confettiAt = -1;
  private long starsAt = -1;
  private int lastStreak;
  private GrillSession.Award seenAward;
  private int seenIndex = -1;

  /** Section bounds from the last layout, shared by painting. */
  private int promptTop;

  private int promptHeight;
  private int statusTop;
  private int statusHeight;
  private int setupChoicesTop;
  private int summaryChipsTop;

  GrillMePanel(GrillMeController controller) {
    this(controller, System::currentTimeMillis);
  }

  GrillMePanel(GrillMeController controller, LongSupplier clock) {
    super(null);
    this.controller = controller;
    this.clock = clock;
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
  }

  /** The panel of the main window. */
  static GrillMePanel live(
      LizzieFrame frame,
      java.util.function.Supplier<featurecat.lizzie.rules.Board> board,
      java.util.function.Supplier<featurecat.lizzie.analysis.Leelaz> engine,
      java.util.function.Supplier<featurecat.lizzie.Config> config) {
    return new GrillMePanel(
        new GrillMeController(new LiveGrillMeHost(frame, board, engine, config)));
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
      if (award.streak() > lastStreak) {
        pulseAt = now;
      }
      if (award.firstTry() && award.grade().verdict() == GrillVerdict.PERFECT) {
        confettiAt = now;
        launchConfetti();
      }
    }
    if (session != null) {
      lastStreak = session.streak();
      if (scoreAt < 0) {
        shownScore = session.score();
      }
    }
    if (controller.phase() == GrillMeController.Phase.SUMMARY && starsAt < 0) {
      starsAt = now;
    } else if (controller.phase() != GrillMeController.Phase.SUMMARY) {
      starsAt = -1;
    }
    if (controller.phase() == GrillMeController.Phase.SETUP && session == null) {
      shownScore = 0;
      lastStreak = 0;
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
        || within(pulseAt, PULSE_MILLIS, now)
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
    for (int i = 0; i < 22; i++) {
      double angle = -Math.PI / 2 + (random.nextDouble() - 0.5) * Math.PI * 1.3;
      double speed = 140 + random.nextDouble() * 160;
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
    switch (phase) {
      case ANSWERING:
        two(
            text("GrillMe.hint", "Hint"),
            controller::hint,
            text("GrillMe.showAnswer", "Show answer"),
            controller::reveal);
        leftButton.setEnabled(controller.bestKnown() && !session.current().hinted());
        rightButton.setEnabled(controller.bestKnown());
        quiet(text("GrillMe.skip", "Skip"), controller::skip);
        break;
      case CHECKING:
        quiet(text("GrillMe.skip", "Skip"), controller::skip);
        break;
      case JUDGED:
        boolean last = session != null && session.index() >= session.size() - 1;
        primary(
            last ? text("GrillMe.results", "See results") : text("GrillMe.next", "Next puzzle"),
            controller::next);
        if (controller.revealed()) {
          two(text("GrillMe.tryAgain", "Try again"), controller::retry, null, null);
        } else {
          two(
              text("GrillMe.tryAgain", "Try again"),
              controller::retry,
              text("GrillMe.showAi", "Show AI move"),
              controller::reveal);
          rightButton.setEnabled(controller.bestKnown());
        }
        break;
      case NO_ENGINE:
        primary(text("GrillMe.checkAgain", "Check again"), controller::checkAgain);
        two(
            text("GrillMe.tryAgain", "Try again"),
            controller::retry,
            text("GrillMe.skip", "Skip"),
            controller::skip);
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
    GrillMeController.Phase phase = controller.phase();
    Graphics2D g = (Graphics2D) getGraphicsForMeasure();
    try {
      int y;
      if (phase == GrillMeController.Phase.SETUP) {
        y = PAD + 34 + 10;
        y += paragraphHeight(g, introRuns(), 14, inner, 21) + 18;
        y += 22;
        setupChoicesTop = y;
        int card = 66;
        for (GrillChoiceCard choice : new GrillChoiceCard[] {blackCard, whiteCard, bothCard}) {
          choice.setBounds(PAD, y, inner, card);
          y += card + 10;
        }
        if (analyseButton.isVisible()) {
          y += paragraphHeight(g, emptyRuns(), 13, inner, 19) + 12;
          analyseButton.setBounds(PAD, y, inner, 42);
        }
        return;
      }
      if (phase == GrillMeController.Phase.SUMMARY) {
        y = PAD + 34 + 12 + 70 + 34 + 26 + 12 + 62 + 16;
        summaryChipsTop = y;
        GrillSession session = controller.session();
        int rows = session == null ? 0 : (session.size() + 4) / 5;
        y += rows * 52 + 8;
        y = placeButtons(y, inner);
        return;
      }
      y = PAD + 34 + 22 + 10 + 14 + 14 + 62 + 16;
      promptTop = y;
      promptHeight = promptHeight(g, inner);
      y += promptHeight + GAP;
      statusTop = y;
      statusHeight = statusHeight(g, inner);
      y += statusHeight;
      if (backButton.isVisible()) {
        backButton.setBounds(PAD, y, inner, 40);
        y += 40 + GAP;
      } else if (statusHeight > 0) {
        y += GAP;
      }
      y = placeButtons(y, inner);
      int endY = Math.max(y + 4, getHeight() - PAD - 36);
      endButton.setBounds(PAD, endY, inner, 36);
    } finally {
      g.dispose();
    }
  }

  private int placeButtons(int y, int inner) {
    if (primaryButton.isVisible()) {
      primaryButton.setBounds(PAD, y, inner, 44);
      y += 44 + 8;
    }
    if (leftButton.isVisible() && rightButton.isVisible()) {
      int half = (inner - 8) / 2;
      leftButton.setBounds(PAD, y, half, 40);
      rightButton.setBounds(PAD + inner - half, y, half, 40);
      y += 40 + 8;
    } else if (leftButton.isVisible()) {
      leftButton.setBounds(PAD, y, inner, 40);
      y += 40 + 8;
    }
    if (quietButton.isVisible()) {
      quietButton.setBounds(PAD, y, inner, 36);
      y += 36 + 8;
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

  private int promptHeight(Graphics2D g, int inner) {
    return 14 + 24 + 8 + paragraphHeight(g, promptRuns(), 14, inner - 28, 21) + 14;
  }

  private int statusHeight(Graphics2D g, int inner) {
    switch (controller.phase()) {
      case ANSWERING:
        List<GrillMeStyle.Run> tip = answeringRuns();
        return paragraphHeight(g, tip, 13, inner, 19);
      case CHECKING:
        return 8 + 10 + 20;
      case JUDGED:
        return verdictCardHeight(g, inner);
      case NO_ENGINE:
        return 14
            + paragraphHeight(
                g,
                runs(text("GrillMe.noEngine", NO_ENGINE), GrillMeStyle.BETTER),
                13,
                inner - 28,
                19)
            + 14;
      default:
        return 0;
    }
  }

  private int verdictCardHeight(Graphics2D g, int inner) {
    int height = 16 + 44 + 6;
    if (!controller.revealed() || controller.grade() != null) {
      height += 18;
    }
    height += 6 + rows().size() * 26 + 14;
    return height;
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

  private void paintHeader(Graphics2D g, String subtitle) {
    GrillMeStyle.paintFlame(g, PAD + 11, PAD + 25, 24, 0);
    String title = text("GrillMe.title", "Grill Me");
    g.setFont(GrillMeStyle.font(title, Font.BOLD, 21));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(title, PAD + 30, PAD + 22);
    if (subtitle != null) {
      g.setFont(GrillMeStyle.font(subtitle, Font.PLAIN, 13));
      g.setColor(GrillMeStyle.MUTED);
      FontMetrics metrics = g.getFontMetrics();
      g.drawString(
          GrillChoiceCard.fit(subtitle, metrics, getWidth() - PAD * 2), PAD, PAD + 34 + 14);
    }
  }

  private void paintSetup(Graphics2D g, int inner) {
    paintHeader(g, null);
    int y = PAD + 34 + 10 + 15;
    y += GrillMeStyle.paintLines(g, GrillMeStyle.wrap(g, introRuns(), 14, inner), 14, PAD, y, 21);
    String choose = text("GrillMe.choose", "Whose blunders?");
    g.setFont(GrillMeStyle.font(choose, Font.BOLD, 13));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(choose, PAD, setupChoicesTop - 9);
    if (analyseButton.isVisible() || (blunders.isEmpty() && analysing)) {
      int top = setupChoicesTop + 3 * 76 + 14;
      GrillMeStyle.paintLines(g, GrillMeStyle.wrap(g, emptyRuns(), 13, inner), 13, PAD, top, 19);
    }
  }

  private void paintRound(Graphics2D g, int inner, long now) {
    GrillSession session = controller.session();
    if (session == null) {
      return;
    }
    paintHeader(g, roundSubtitle(session));
    int y = PAD + 34 + 22 + 10;
    paintProgress(g, session, y, inner);
    y += 14 + 14;
    paintStats(g, session, y, inner, now);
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
            g, GrillMeStyle.wrap(g, answeringRuns(), 13, inner), 13, PAD, statusTop + 14, 19);
        break;
      case CHECKING:
        paintChecking(g, inner, now);
        break;
      case JUDGED:
        paintVerdict(g, inner, now);
        break;
      case NO_ENGINE:
        paintNotice(g, inner, text("GrillMe.noEngine", NO_ENGINE));
        break;
      default:
        break;
    }
  }

  private void paintProgress(Graphics2D g, GrillSession session, int y, int inner) {
    String count = (Math.min(session.index() + 1, session.size())) + " / " + session.size();
    g.setFont(GrillMeStyle.font(count, Font.BOLD, 12));
    FontMetrics metrics = g.getFontMetrics();
    int countWidth = metrics.stringWidth(count);
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(count, PAD + inner - countWidth, y + 11);
    int available = inner - countWidth - 12;
    int n = session.size();
    int step = Math.max(6, Math.min(18, available / Math.max(1, n)));
    int dot = Math.max(5, Math.min(10, step - 5));
    for (int i = 0; i < n; i++) {
      GrillSession.Entry entry = session.entries().get(i);
      int cx = PAD + i * step + dot / 2 + 1;
      int cy = y + 7;
      if (i == session.index() && controller.ownsBoard()) {
        g.setColor(GrillMeStyle.alpha(GrillMeStyle.FLAME, 70));
        g.fillOval(cx - dot / 2 - 3, cy - dot / 2 - 3, dot + 6, dot + 6);
        g.setColor(GrillMeStyle.FLAME);
        g.fillOval(cx - dot / 2, cy - dot / 2, dot, dot);
      } else if (entry.outcome() == GrillSession.Outcome.PENDING) {
        g.setColor(GrillMeStyle.PENDING);
        g.setStroke(new BasicStroke(1.5f));
        g.drawOval(cx - dot / 2, cy - dot / 2, dot - 1, dot - 1);
      } else {
        g.setColor(GrillMeStyle.outcomeColor(entry.outcome()));
        g.fillOval(cx - dot / 2, cy - dot / 2, dot, dot);
      }
    }
  }

  private void paintStats(Graphics2D g, GrillSession session, int y, int inner, long now) {
    int tile = (inner - 16) / 3;
    String[] labels = {
      text("GrillMe.score", "Score"),
      text("GrillMe.streak", "Streak"),
      text("GrillMe.solved", "Solved")
    };
    String[] values = {
      Integer.toString(shownScore),
      Integer.toString(session.streak()),
      session.solvedFirstTry() + "/" + session.size()
    };
    for (int i = 0; i < 3; i++) {
      int x = PAD + i * (tile + 8);
      g.setColor(GrillMeStyle.SURFACE);
      g.fillRoundRect(x, y, tile, 62, 16, 16);
      g.setColor(GrillMeStyle.LINE);
      g.drawRoundRect(x, y, tile - 1, 61, 16, 16);
      g.setFont(GrillMeStyle.font(labels[i], Font.PLAIN, 12));
      g.setColor(GrillMeStyle.MUTED);
      g.drawString(labels[i], x + 12, y + 20);
      g.setFont(GrillMeStyle.font(values[i], Font.BOLD, 22));
      g.setColor(GrillMeStyle.TEXT);
      int valueX = x + 12;
      if (i == 1) {
        double pulse =
            within(pulseAt, PULSE_MILLIS, now)
                ? Math.sin(Math.PI * progress(pulseAt, PULSE_MILLIS, now))
                : 0;
        float heat = session.streak() >= 2 ? 0.55f + (float) pulse * 0.45f : (float) pulse;
        float size = 20 + (float) pulse * 6;
        if (session.streak() > 0 || pulse > 0) {
          GrillMeStyle.paintFlame(g, x + 21, y + 52, size, heat);
          valueX = x + 36;
          g.setColor(session.streak() >= 2 ? GrillMeStyle.FLAME_HOT : GrillMeStyle.TEXT);
        } else {
          g.setColor(GrillMeStyle.MUTED);
        }
      }
      g.drawString(values[i], valueX, y + 50);
    }
  }

  private void paintPrompt(Graphics2D g, GrillSession session, int inner) {
    GrillSession.Entry entry = session.current();
    if (entry == null) {
      return;
    }
    GrillPuzzle puzzle = entry.puzzle();
    int top = promptTop;
    g.setColor(GrillMeStyle.SURFACE);
    g.fillRoundRect(PAD, top, inner, promptHeight, 18, 18);
    g.setPaint(
        new GradientPaint(
            PAD,
            top,
            GrillMeStyle.alpha(GrillMeStyle.FLAME, 34),
            PAD,
            top + 60,
            GrillMeStyle.alpha(GrillMeStyle.FLAME, 0)));
    g.fillRoundRect(PAD, top, inner, Math.min(promptHeight, 60), 18, 18);
    g.setColor(GrillMeStyle.LINE);
    g.drawRoundRect(PAD, top, inner - 1, promptHeight - 1, 18, 18);
    int x = PAD + 14;
    int rowY = top + 14;
    GrillMeStyle.paintStone(g, x + 10, rowY + 11, 10, puzzle.black());
    String toPlay =
        puzzle.black()
            ? text("GrillMe.toPlay.black", "Black to play")
            : text("GrillMe.toPlay.white", "White to play");
    g.setFont(GrillMeStyle.font(toPlay, Font.BOLD, 16));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(toPlay, x + 28, rowY + 17);
    String move = format("GrillMe.moveNumber", "Move {0}", puzzle.moveNumber());
    g.setFont(GrillMeStyle.font(move, Font.PLAIN, 13));
    g.setColor(GrillMeStyle.MUTED);
    FontMetrics metrics = g.getFontMetrics();
    g.drawString(move, PAD + inner - 14 - metrics.stringWidth(move), rowY + 16);
    GrillMeStyle.paintLines(
        g, GrillMeStyle.wrap(g, promptRuns(), 14, inner - 28), 14, x, rowY + 24 + 8 + 15, 21);
  }

  private void paintChecking(Graphics2D g, int inner, long now) {
    int y = statusTop + 4;
    double done =
        featurecat.lizzie.training.GrillCheck.progress(controller.visits(), controller.target());
    g.setColor(GrillMeStyle.SURFACE);
    g.fillRoundRect(PAD, y, inner, 8, 8, 8);
    int filled = (int) Math.round(inner * Math.max(0.04, done));
    g.setPaint(
        new GradientPaint(PAD, y, GrillMeStyle.FLAME, PAD + inner, y, GrillMeStyle.FLAME_HOT));
    g.fillRoundRect(PAD, y, filled, 8, 8, 8);
    double phase = (now % 1200) / 1200.0;
    int shine = (int) (PAD - 60 + phase * (filled + 120));
    Graphics2D clip = (Graphics2D) g.create();
    try {
      clip.clip(new java.awt.geom.RoundRectangle2D.Float(PAD, y, filled, 8, 8, 8));
      clip.setPaint(
          new GradientPaint(
              shine - 30,
              y,
              GrillMeStyle.alpha(Color.WHITE, 0),
              shine,
              y,
              GrillMeStyle.alpha(Color.WHITE, 120),
              true));
      clip.fillRect(shine - 30, y, 60, 8);
    } finally {
      clip.dispose();
    }
    String label = text("GrillMe.checking", "Checking your move…");
    g.setFont(GrillMeStyle.font(label, Font.PLAIN, 13));
    g.setColor(GrillMeStyle.BODY);
    g.drawString(label, PAD, y + 8 + 22);
    String detail =
        format("GrillMe.visits", "{0} / {1} visits", controller.visits(), controller.target());
    g.setFont(GrillMeStyle.font(detail, Font.PLAIN, 12));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(detail, PAD + inner - g.getFontMetrics().stringWidth(detail), y + 8 + 22);
  }

  private void paintNotice(Graphics2D g, int inner, String message) {
    g.setColor(GrillMeStyle.alpha(GrillMeStyle.BETTER, 26));
    g.fillRoundRect(PAD, statusTop, inner, statusHeight, 16, 16);
    g.setColor(GrillMeStyle.alpha(GrillMeStyle.BETTER, 110));
    g.drawRoundRect(PAD, statusTop, inner - 1, statusHeight - 1, 16, 16);
    GrillMeStyle.paintLines(
        g,
        GrillMeStyle.wrap(g, runs(message, GrillMeStyle.BETTER), 13, inner - 28),
        13,
        PAD + 14,
        statusTop + 14 + 14,
        19);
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
    g.fillRoundRect(PAD, top, inner, statusHeight, 18, 18);
    g.setPaint(
        new GradientPaint(
            PAD, top, GrillMeStyle.alpha(color, 46), PAD, top + 70, GrillMeStyle.alpha(color, 0)));
    g.fillRoundRect(PAD, top, inner, Math.min(statusHeight, 70), 18, 18);
    g.setColor(GrillMeStyle.alpha(color, 120));
    g.drawRoundRect(PAD, top, inner - 1, statusHeight - 1, 18, 18);
    double pop = GrillMeStyle.popScale(progress(popAt, POP_MILLIS, now));
    int cx = PAD + 16 + 20;
    int cy = top + 16 + 22;
    Graphics2D badge = (Graphics2D) g.create();
    try {
      badge.translate(cx, cy);
      badge.scale(pop, pop);
      if (grade != null) {
        GrillMeStyle.paintVerdictIcon(badge, grade.verdict(), grade.gameMove(), 0, 0, 20);
      } else {
        badge.setColor(GrillBoardMarks.AI_MOVE);
        badge.fillOval(-20, -20, 40, 40);
        badge.setColor(new Color(0x0b, 0x26, 0x22));
        badge.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        FontMetrics m = badge.getFontMetrics();
        badge.drawString("AI", -m.stringWidth("AI") / 2, (m.getAscent() - m.getDescent()) / 2);
      }
    } finally {
      badge.dispose();
    }
    String title = verdictTitle(grade);
    int textX = cx + 20 + 12;
    String pointsText = award != null && award.firstTry() ? "+" + award.points() : null;
    int pillWidth = 0;
    if (pointsText != null) {
      g.setFont(GrillMeStyle.font(pointsText, Font.BOLD, 15));
      pillWidth = g.getFontMetrics().stringWidth(pointsText) + 20;
      int px = PAD + inner - 14 - pillWidth;
      int py = cy - 14;
      g.setColor(GrillMeStyle.alpha(color, 50));
      g.fillRoundRect(px, py, pillWidth, 28, 28, 28);
      g.setColor(color);
      g.drawString(pointsText, px + 10, py + 20);
    }
    Graphics2D titleG = (Graphics2D) g.create();
    try {
      float alpha = (float) Math.min(1, progress(popAt, POP_MILLIS, now) * 2.2);
      titleG.setComposite(
          AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.05f, alpha)));
      titleG.setFont(GrillMeStyle.font(title, Font.BOLD, 19));
      titleG.setColor(color);
      FontMetrics m = titleG.getFontMetrics();
      titleG.drawString(
          GrillChoiceCard.fit(title, m, PAD + inner - 18 - pillWidth - textX), textX, cy + 7);
    } finally {
      titleG.dispose();
    }
    int y = top + 16 + 44 + 6;
    if (!controller.revealed() || grade != null) {
      String note = verdictNote(grade, award);
      g.setFont(GrillMeStyle.font(note, Font.PLAIN, 12));
      g.setColor(
          award != null && award.streakBonus() > 0 ? GrillMeStyle.FLAME_HOT : GrillMeStyle.MUTED);
      g.drawString(GrillChoiceCard.fit(note, g.getFontMetrics(), inner - 28), PAD + 14, y + 12);
      y += 18;
    }
    y += 6;
    for (String[] row : rows()) {
      paintRow(g, row, y, inner);
      y += 26;
    }
    if (!particles.isEmpty() && within(confettiAt, CONFETTI_MILLIS, now)) {
      double t = (now - confettiAt) / 1000.0;
      float fade = (float) Math.max(0, 1 - (now - confettiAt) / (double) CONFETTI_MILLIS);
      Graphics2D confetti = (Graphics2D) g.create();
      try {
        confetti.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, fade));
        for (Particle p : particles) {
          double px = cx + p.vx() * t;
          double py = cy + p.vy() * t + 260 * t * t;
          Graphics2D piece = (Graphics2D) confetti.create();
          piece.translate(px, py);
          piece.rotate(p.spin() + t * 9);
          piece.setColor(p.color());
          piece.fillRoundRect(-p.size(), -p.size() / 2, p.size() * 2, p.size(), 2, 2);
          piece.dispose();
        }
      } finally {
        confetti.dispose();
      }
    }
  }

  private void paintRow(Graphics2D g, String[] row, int y, int inner) {
    int x = PAD + 14;
    g.setFont(GrillMeStyle.font(row[0], Font.PLAIN, 13));
    g.setColor(GrillMeStyle.MUTED);
    g.drawString(row[0], x, y + 17);
    int moveX = x + 104;
    if ("game".equals(row[4])) {
      g.setColor(GrillBoardMarks.GAME_MOVE);
      g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g.drawLine(moveX, y + 8, moveX + 8, y + 16);
      g.drawLine(moveX, y + 16, moveX + 8, y + 8);
    } else if ("ai".equals(row[4])) {
      g.setColor(GrillBoardMarks.AI_MOVE);
      g.setStroke(new BasicStroke(2f));
      g.drawOval(moveX - 1, y + 6, 11, 11);
    } else {
      Color ring = row[5] == null ? GrillMeStyle.CHECKING : Color.decode(row[5]);
      g.setColor(ring);
      g.setStroke(new BasicStroke(2.2f));
      g.drawOval(moveX - 1, y + 6, 11, 11);
    }
    g.setFont(GrillMeStyle.font(row[1], Font.BOLD, 14));
    g.setColor(GrillMeStyle.TEXT);
    g.drawString(row[1], moveX + 18, y + 17);
    String loss = row[2];
    String points = row[3];
    int right = PAD + inner - 14;
    if (points != null) {
      g.setFont(GrillMeStyle.font(points, Font.PLAIN, 12));
      g.setColor(GrillMeStyle.MUTED);
      int w = g.getFontMetrics().stringWidth(points);
      g.drawString(points, right - w, y + 17);
      right -= w + 10;
    }
    if (loss != null) {
      g.setFont(GrillMeStyle.font(loss, Font.BOLD, 13));
      g.setColor(row[6] == null ? GrillMeStyle.BODY : Color.decode(row[6]));
      int w = g.getFontMetrics().stringWidth(loss);
      g.drawString(loss, right - w, y + 17);
    }
  }

  private void paintSummary(Graphics2D g, int inner, long now) {
    GrillSession session = controller.session();
    if (session == null) {
      return;
    }
    paintHeader(g, null);
    int y = PAD + 34 + 12;
    int stars = session.stars();
    for (int i = 0; i < 3; i++) {
      double t = progress(starsAt < 0 ? -1 : starsAt + i * 180L, 420, now);
      double scale = i < stars ? GrillMeStyle.popScale(t) : 1;
      float cx = getWidth() / 2f + (i - 1) * 62;
      float cy = y + 34 - (i == 1 ? 6 : 0);
      Graphics2D star = (Graphics2D) g.create();
      try {
        star.translate(cx, cy);
        star.scale(Math.max(0.01, scale), Math.max(0.01, scale));
        GrillMeStyle.paintStar(star, 0, 0, i == 1 ? 27 : 22, i < stars && t > 0);
      } finally {
        star.dispose();
      }
    }
    y += 70;
    String headline = text("GrillMe.summary.title" + stars, SUMMARY_TITLES[stars]);
    g.setFont(GrillMeStyle.font(headline, Font.BOLD, 22));
    g.setColor(GrillMeStyle.TEXT);
    FontMetrics hm = g.getFontMetrics();
    g.drawString(headline, (getWidth() - hm.stringWidth(headline)) / 2, y + 24);
    y += 34;
    String solved =
        format(
            "GrillMe.summary.solved",
            "Solved {0} of {1} at the first try",
            session.solvedFirstTry(),
            session.size());
    g.setFont(GrillMeStyle.font(solved, Font.PLAIN, 13));
    g.setColor(GrillMeStyle.MUTED);
    FontMetrics sm = g.getFontMetrics();
    g.drawString(
        GrillChoiceCard.fit(solved, sm, inner),
        (getWidth() - Math.min(inner, sm.stringWidth(solved))) / 2,
        y + 16);
    y += 26 + 12;
    int tile = (inner - 16) / 3;
    String[][] stats = {
      {text("GrillMe.score", "Score"), Integer.toString(session.score())},
      {text("GrillMe.bestStreak", "Best streak"), Integer.toString(session.bestStreak())},
      {text("GrillMe.solved", "Solved"), session.solvedFirstTry() + "/" + session.size()}
    };
    for (int i = 0; i < 3; i++) {
      int x = PAD + i * (tile + 8);
      g.setColor(GrillMeStyle.SURFACE);
      g.fillRoundRect(x, y, tile, 62, 16, 16);
      g.setColor(GrillMeStyle.LINE);
      g.drawRoundRect(x, y, tile - 1, 61, 16, 16);
      g.setFont(GrillMeStyle.font(stats[i][0], Font.PLAIN, 12));
      g.setColor(GrillMeStyle.MUTED);
      g.drawString(GrillChoiceCard.fit(stats[i][0], g.getFontMetrics(), tile - 20), x + 12, y + 20);
      g.setFont(GrillMeStyle.font(stats[i][1], Font.BOLD, 22));
      g.setColor(i == 1 && session.bestStreak() >= 2 ? GrillMeStyle.FLAME_HOT : GrillMeStyle.TEXT);
      g.drawString(stats[i][1], x + 12, y + 50);
    }
    paintChips(g, session, inner);
  }

  private void paintChips(Graphics2D g, GrillSession session, int inner) {
    int chip = (inner - 4 * 6) / 5;
    for (int i = 0; i < session.size(); i++) {
      GrillSession.Entry entry = session.entries().get(i);
      int x = PAD + (i % 5) * (chip + 6);
      int y = summaryChipsTop + (i / 5) * 52;
      Color color = GrillMeStyle.outcomeColor(entry.outcome());
      g.setColor(GrillMeStyle.SURFACE);
      g.fillRoundRect(x, y, chip, 46, 12, 12);
      g.setColor(GrillMeStyle.alpha(color, 150));
      g.drawRoundRect(x, y, chip - 1, 45, 12, 12);
      GrillMeStyle.paintStone(g, x + 13, y + 15, 6, entry.puzzle().black());
      String number = Integer.toString(entry.puzzle().moveNumber());
      g.setFont(GrillMeStyle.font(number, Font.BOLD, 13));
      g.setColor(GrillMeStyle.TEXT);
      g.drawString(number, x + 24, y + 20);
      String label = outcomeLabel(entry.outcome());
      g.setFont(GrillMeStyle.font(label, Font.PLAIN, 11));
      g.setColor(color);
      g.drawString(GrillChoiceCard.fit(label, g.getFontMetrics(), chip - 12), x + 7, y + 38);
    }
  }

  // ---- texts ----

  private static final String NO_ENGINE =
      "The engine is not analysing, so this move cannot be checked. Start the analysis (Space) and"
          + " check again.";
  private static final String[] SUMMARY_TITLES = {
    "Tough round!", "Keep at it!", "Nice work!", "Outstanding!"
  };

  private List<GrillMeStyle.Run> introRuns() {
    return runs(
        text(
            "GrillMe.intro",
            "Find a better move than each blunder of this game. The candidate moves of the AI stay"
                + " hidden until you answer, and the engine checks every answer."),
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
    return runs(message, GrillMeStyle.MUTED);
  }

  private List<GrillMeStyle.Run> answeringRuns() {
    GrillSession session = controller.session();
    boolean hinted = session != null && session.current() != null && session.current().hinted();
    if (controller.away()) {
      return runs(text("GrillMe.away", "The board shows another position."), GrillMeStyle.BETTER);
    }
    if (controller.revealed()) {
      return runs(
          text("GrillMe.practice", "Practice try: only the first try scores."), GrillMeStyle.MUTED);
    }
    return hinted
        ? runs(
            text(
                "GrillMe.hintShown",
                "The best move is in the marked area. A hint halves the points."),
            GrillBoardMarks.AI_MOVE)
        : runs(
            text("GrillMe.clickToAnswer", "Click the board to play your answer."),
            GrillMeStyle.MUTED);
  }

  private List<GrillMeStyle.Run> promptRuns() {
    GrillSession session = controller.session();
    GrillSession.Entry entry = session == null ? null : session.current();
    if (entry == null) {
      return List.of();
    }
    GrillPuzzle puzzle = entry.puzzle();
    String player =
        puzzle.black() ? text("GrillMe.side.black", "Black") : text("GrillMe.side.white", "White");
    String loss = lossText(puzzle.gameWinrateLoss(), puzzle.gameScoreLoss());
    String pattern =
        text("GrillMe.prompt", "In the game, {0} played {1} and lost {2}. Find a better move.");
    List<GrillMeStyle.Run> runs = new ArrayList<>();
    String[] args = {player, puzzle.gameMove(), loss};
    Color[] colors = {GrillMeStyle.BODY, GrillBoardMarks.GAME_MOVE, GrillMeStyle.MISS};
    boolean[] bold = {false, true, true};
    int i = 0;
    while (i < pattern.length()) {
      int open = pattern.indexOf('{', i);
      if (open < 0 || open + 2 >= pattern.length() || pattern.charAt(open + 2) != '}') {
        runs.add(
            new GrillMeStyle.Run(
                pattern.substring(i).replace("''", "'"), GrillMeStyle.BODY, false));
        break;
      }
      if (open > i) {
        runs.add(
            new GrillMeStyle.Run(
                pattern.substring(i, open).replace("''", "'"), GrillMeStyle.BODY, false));
      }
      int arg = pattern.charAt(open + 1) - '0';
      if (arg >= 0 && arg < args.length) {
        runs.add(new GrillMeStyle.Run(args[arg], colors[arg], bold[arg]));
      }
      i = open + 3;
    }
    return runs;
  }

  /** "24% (8.5 points)" for the prompt. */
  static String lossText(double winrate, double score) {
    String percent = percent(winrate);
    return Double.isFinite(score)
        ? format("GrillMe.lossWithPoints", "{0} ({1} points)", percent, decimal(score))
        : percent;
  }

  static String percent(double value) {
    return (value >= 9.95 ? Long.toString(Math.round(value)) : decimal(value)) + "%";
  }

  static String decimal(double value) {
    return String.format(Locale.ROOT, "%.1f", Math.max(0, value));
  }

  private String roundSubtitle(GrillSession session) {
    return sideTitle(session.side())
        + "  ·  "
        + format("GrillMe.puzzles", "{0} puzzles", session.size());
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
      return text("GrillMe.verdict.gameMove", "That is the game move");
    }
    switch (grade.verdict()) {
      case PERFECT:
        return text("GrillMe.verdict.perfect", "Perfect!");
      case GREAT:
        return text("GrillMe.verdict.great", "Great move!");
      case GOOD:
        return text("GrillMe.verdict.good", "Good move");
      case BETTER:
        return text("GrillMe.verdict.better", "Better, not there yet");
      case MISS:
      default:
        return text("GrillMe.verdict.miss", "Not quite");
    }
  }

  private String verdictNote(GrillGrade grade, GrillSession.Award award) {
    if (award != null && !award.firstTry()) {
      return text("GrillMe.practice", "Practice try: only the first try scores.");
    }
    if (award != null && award.streakBonus() > 0) {
      return format(
          "GrillMe.streakBonus",
          "+{0} streak bonus · {1} in a row",
          award.streakBonus(),
          award.streak());
    }
    if (grade != null && grade.playedBest()) {
      return text("GrillMe.note.best", "Exactly the move of the AI.");
    }
    if (grade != null && grade.verdict().solved()) {
      return text("GrillMe.note.solved", "The AI move is marked on the board too.");
    }
    if (grade != null && grade.verdict() == GrillVerdict.BETTER) {
      return text("GrillMe.note.better", "Better than the game, but there is more. Try again?");
    }
    return text("GrillMe.note.miss", "Try again, or ask for the AI move.");
  }

  /** The rows of the verdict card: label, move, loss, points, kind, ring colour, loss colour. */
  private List<String[]> rows() {
    List<String[]> rows = new ArrayList<>();
    GrillGrade grade = controller.grade();
    GrillSession session = controller.session();
    GrillPuzzle puzzle =
        session == null || session.current() == null ? null : session.current().puzzle();
    if (puzzle == null) {
      return rows;
    }
    if (grade != null && !grade.gameMove()) {
      Color color = GrillMeStyle.verdictColor(grade.verdict(), false);
      rows.add(
          new String[] {
            text("GrillMe.yourMove", "Your move"),
            grade.move(),
            loss(grade.winrateLoss()),
            grade.hasScore() ? points(grade.scoreLoss()) : null,
            "answer",
            hex(color),
            hex(color)
          });
    }
    rows.add(
        new String[] {
          text("GrillMe.gameMove", "Game move"),
          puzzle.gameMove(),
          loss(puzzle.gameWinrateLoss()),
          puzzle.hasScore() ? points(puzzle.gameScoreLoss()) : null,
          "game",
          null,
          hex(GrillMeStyle.MISS)
        });
    boolean showAi =
        controller.revealed() || (grade != null && grade.verdict().solved() && !grade.playedBest());
    String best = controller.bestMove();
    if (showAi && best != null) {
      rows.add(
          new String[] {
            text("GrillMe.aiMove", "AI move"),
            best,
            text("GrillMe.best", "Best"),
            null,
            "ai",
            null,
            hex(GrillBoardMarks.AI_MOVE)
          });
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
