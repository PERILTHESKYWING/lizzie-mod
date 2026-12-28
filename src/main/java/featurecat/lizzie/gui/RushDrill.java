package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.practice.Puzzle;
import featurecat.lizzie.practice.PuzzlePool;
import featurecat.lizzie.practice.PuzzleRating;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Cursor;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * "Three minutes": as many puzzles as fit, each harder than the last, until the time is up or three
 * are missed. The clock stands still while a puzzle is on its way.
 */
final class RushDrill implements Drill {
  static final String KIND = "rush";
  static final String RESULT = "rush-result";
  static final int MILLIS = 3 * 60 * 1000;
  static final int LIVES = 3;

  /** So many have to be ready before it starts. */
  static final int NEEDED = 12;

  private static final int EASIER = 500;
  private static final int STEP = 45;
  private static final int GLANCE = 420;
  private static final int LOOK = 1100;

  enum Stage {
    READY,
    PLAYING,
    BETWEEN,
    OVER
  }

  private final PracticeDesk desk;
  private final PracticeBoard board;
  private final PuzzlePool pool;
  private final LongSupplier clock;
  private final StudyColumn view = new StudyColumn(StudyUi.PAD);
  private final PracticeAsk ask = new PracticeAsk();
  private final RushClock panel = new RushClock();
  private final StudyButton start;
  private final StudyButton again;
  private final StudyButton misses;
  private final StudyNotice notice;
  private final Timer tick = new Timer(100, event -> tick());
  private final Timer pause = new Timer(GLANCE, event -> next());

  private Stage stage = Stage.READY;
  private Puzzle puzzle;
  private boolean open;
  private int solved;
  private int missed;
  private final List<Puzzle> missedOnes = new ArrayList<>();
  private int looking;
  private long left;
  private long since;
  private long askedAt;

  RushDrill(PracticeDesk desk, PracticeBoard board, PuzzlePool pool) {
    this(desk, board, pool, System::currentTimeMillis);
  }

  RushDrill(PracticeDesk desk, PracticeBoard board, PuzzlePool pool, LongSupplier clock) {
    this.desk = desk;
    this.board = board;
    this.pool = pool;
    this.clock = clock;
    this.notice = new StudyNotice(desk);
    pause.setRepeats(false);
    start = StudyButton.main(StudyTexts.get("Study.rush.start"), this::start);
    again = StudyButton.main(StudyTexts.get("Study.rush.again"), this::start);
    misses = StudyButton.words(StudyTexts.get("Study.rush.misses"), this::lookAtMiss);
    view.setBorder(BorderFactory.createEmptyBorder(4, 0, 16, 0));
    view.put(ask, 0);
    view.put(panel, 20);
    view.put(start, 20);
    view.put(again, 20);
    view.put(StudyRow.natural(18, misses), 10);
    view.put(notice.view(), 14);
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.rush");
  }

  @Override
  public String sign() {
    return "X.X/.X./X.X";
  }

  private int best() {
    return desk.answers().of(RESULT).stream().mapToInt(AnswerLog.Answer::level).max().orElse(0);
  }

  @Override
  public String reached() {
    int best = best();
    return best == 0 ? StudyTexts.get("Study.rush.about") : StudyTexts.get("Study.rush.best", best);
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    board.show(new GoPosition(19, 19)); // not the last drill's position
    pool.open(this::searched);
    ready();
  }

  @Override
  public void closed() {
    open = false;
    tick.stop();
    pause.stop();
    pool.close();
    board.stop();
    board.overlay().clear();
    board.ghost(null);
    stage = Stage.READY;
    puzzle = null;
  }

  private void searched(Throwable failure) {
    SwingUtilities.invokeLater(
        () -> {
          if (!open) return;
          if (failure != null && pool.waiting(p -> true) < NEEDED) {
            notice.failed(
                failure,
                () -> {
                  notice.hide();
                  pool.open(this::searched);
                });
          }
          if (stage == Stage.READY) ready();
          else if (stage == Stage.BETWEEN && puzzle == null && !pause.isRunning()) {
            if (failure == null) next();
            else if (solved + missed == 0) ready();
            else over(); // no more puzzles will come
          }
        });
  }

  /** Before the first puzzle: the start button, or how many are still missing. */
  private void ready() {
    stage = Stage.READY;
    int waiting = pool.waiting(p -> !PuzzleDrill.seen(desk.answers()).contains(p.id()));
    boolean enough = waiting >= NEEDED;
    ask.ask(
        enough
            ? StudyTexts.get("Study.rush.about")
            : StudyTexts.get("Study.rush.finding", waiting, NEEDED),
        null);
    panel.show(MILLIS, 0, LIVES, best());
    start.setVisible(enough);
    again.setVisible(false);
    misses.setVisible(false);
    StudyPanel.refresh(view);
  }

  void start() {
    if (stage != Stage.READY && stage != Stage.OVER) return;
    solved = 0;
    missed = 0;
    missedOnes.clear();
    looking = 0;
    left = MILLIS;
    start.setVisible(false);
    again.setVisible(false);
    misses.setVisible(false);
    next();
  }

  private void next() {
    pause.stop();
    double rating =
        PuzzleRating.after(desk.settings().rank(), desk.answers().of(PuzzleDrill.KIND)).value();
    double wanted = rating - EASIER + STEP * (solved + missed);
    puzzle = pool.take(wanted, p -> true, PuzzleDrill.seen(desk.answers())).orElse(null);
    pool.open(this::searched);
    if (puzzle == null) {
      stage = Stage.BETWEEN;
      ask.ask(StudyTexts.get("Study.puzzle.looking"), null);
      return;
    }
    board.show(puzzle.position());
    board.last(puzzle.last());
    board.ghost(puzzle.isBlackToMove());
    board.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    ask.ask(
        StudyTexts.get(puzzle.isBlackToMove() ? "Study.puzzle.black" : "Study.puzzle.white"),
        puzzle.isBlackToMove());
    stage = Stage.PLAYING;
    since = clock.getAsLong();
    askedAt = since;
    tick.start();
    StudyPanel.refresh(view);
  }

  private long remaining() {
    return stage == Stage.PLAYING ? Math.max(0, left - (clock.getAsLong() - since)) : left;
  }

  void tick() {
    if (stage != Stage.PLAYING) return;
    long now = remaining();
    panel.show(now, solved, LIVES - missed, best());
    if (now == 0) {
      left = 0;
      over();
    }
  }

  @Override
  public void clicked(int point) {
    if (stage != Stage.PLAYING || !puzzle.position().isLegal(point)) return;
    left = remaining();
    if (left == 0) {
      over();
      return;
    }
    stage = Stage.BETWEEN;
    tick.stop();
    boolean ok = puzzle.right().contains(point);
    int width = puzzle.game().start().width();
    int height = puzzle.game().start().height();
    desk.answers()
        .add(
            PuzzleDrill.answer(
                KIND,
                puzzle,
                StudyQuery.name(point, width, height),
                ok,
                clock.getAsLong() - askedAt));
    byte colour = puzzle.isBlackToMove() ? GoPosition.BLACK : GoPosition.WHITE;
    board.ghost(null);
    board.overlay().clear();
    board.play(point, colour, "");
    if (ok) {
      solved++;
      ask.right(StudyTexts.get("Study.right"));
    } else {
      missed++;
      missedOnes.add(puzzle);
      int best = puzzle.right().get(0);
      ask.wrong(
          StudyTexts.get(
              "Study.rush.no",
              StudyQuery.name(point, width, height),
              StudyQuery.name(best, width, height)));
      board.overlay().ring(best, StudyUi.GREEN, 0);
      board.draw();
    }
    puzzle = null;
    panel.show(left, solved, LIVES - missed, best());
    if (missed >= LIVES) {
      over();
    } else {
      pause.setInitialDelay(ok ? GLANCE : LOOK);
      pause.restart();
    }
  }

  private void over() {
    tick.stop();
    stage = Stage.OVER;
    board.ghost(null);
    int before = best();
    desk.answers()
        .add(
            new AnswerLog.Answer(
                Instant.now(),
                RESULT,
                "",
                String.valueOf(solved),
                "",
                solved > before,
                solved,
                missed,
                "",
                0,
                "",
                MILLIS - left));
    ask.ask(
        StudyTexts.get(
            solved > before && before > 0
                ? "Study.rush.record"
                : missed >= LIVES
                    ? "Study.rush.over"
                    : left == 0 ? "Study.rush.timeUp" : "Study.rush.ranOut",
            solved),
        null);
    panel.over(solved, best());
    again.setVisible(true);
    misses.setVisible(!missedOnes.isEmpty());
    StudyPanel.refresh(view);
  }

  /** The puzzles missed in this run, one after the other, with the right move played out. */
  void lookAtMiss() {
    if (stage != Stage.OVER || missedOnes.isEmpty()) return;
    Puzzle miss = missedOnes.get(looking++ % missedOnes.size());
    int width = miss.game().start().width();
    int height = miss.game().start().height();
    ask.ask(
        StudyTexts.get(
            "Study.rush.miss",
            StudyQuery.name(miss.right().get(0), width, height),
            String.valueOf(Math.round(miss.gap()))),
        miss.isBlackToMove());
    board.playLine(miss.position(), miss.line(), PuzzleDrill.SHOWN, PuzzleDrill.BEAT);
  }

  @Override
  public boolean typed(KeyEvent event) {
    if ((start.isVisible() || again.isVisible()) && event.getKeyCode() == KeyEvent.VK_ENTER) {
      start();
      return true;
    }
    return false;
  }

  // For tests

  Stage stage() {
    return stage;
  }

  int solved() {
    return solved;
  }

  String said() {
    return ask.text();
  }

  int missed() {
    return missed;
  }

  Puzzle puzzle() {
    return puzzle;
  }

  /** The next puzzle now, without the glance at the last one. */
  void goOn() {
    if (pause.isRunning()) next();
  }

  List<Timer> timers() {
    return List.of(tick, pause);
  }
}
