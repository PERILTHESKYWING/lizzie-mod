package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.CanonicalPosition;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.practice.Puzzle;
import featurecat.lizzie.practice.PuzzlePool;
import featurecat.lizzie.practice.PuzzleRating;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.MoveCheck;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Cursor;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * "Puzzles": one right move in a position of a real game, as hard as the player is strong. The
 * first try moves the rating. A wrong move is played out, so the board shows what is wrong with it;
 * then it can be tried again or looked up.
 */
final class PuzzleDrill implements Drill {
  static final String KIND = "puzzle";
  private static final String PHASE_KEY = "study-puzzle-phase";
  private static final int VISITS = 160;
  static final int BEAT = 480;
  static final int SHOWN = 7;

  /** A look that takes longer than this says so; most are over before. */
  private static final int SLOW = 600;

  enum Stage {
    WAITING,
    ASKING,
    JUDGING,
    WRONG,
    DONE
  }

  private final PracticeDesk desk;
  private final PracticeBoard board;
  private final PuzzlePool pool;
  private final StudyAsk asking;
  private final StudyColumn view = new StudyColumn(StudyUi.PAD);
  private final PracticeAsk ask = new PracticeAsk();
  private final PuzzleScore score = new PuzzleScore(StudyTexts.get("Study.puzzle.rating"));
  private final StudyText detail = StudyText.body("");
  private final StudyText from = StudyText.muted("");
  private final StudyButton next;
  private final StudyButton retry;
  private final StudyButton showMe;
  private final List<StudyButton> phases = new ArrayList<>();
  private final StudyNotice notice;

  private Stage stage = Stage.WAITING;
  private Puzzle puzzle;
  private Puzzle.Phase phase;
  private boolean firstTry;
  private boolean open;
  private int given = -1;
  private long askedAt;
  private final Timer slow = new Timer(SLOW, event -> stillLooking());

  PuzzleDrill(PracticeDesk desk, PracticeBoard board, PuzzlePool pool) {
    this.desk = desk;
    this.board = board;
    this.pool = pool;
    this.asking = new StudyAsk(failure -> wrong(given, List.of(), Double.NaN));
    this.notice = new StudyNotice(desk);
    next = StudyButton.main(StudyTexts.get("Study.next"), this::next);
    retry = StudyButton.words(StudyTexts.get("Study.retry"), this::retry);
    showMe = StudyButton.words(StudyTexts.get("Study.showMe"), this::showMe);
    addPhase("Study.puzzle.all", null);
    addPhase("Study.puzzle.opening", Puzzle.Phase.OPENING);
    addPhase("Study.puzzle.middle", Puzzle.Phase.MIDDLE);
    addPhase("Study.puzzle.end", Puzzle.Phase.END);
    view.setBorder(BorderFactory.createEmptyBorder(4, 0, 16, 0));
    view.put(ask, 0);
    view.put(detail, 14);
    view.put(next, 14);
    view.put(StudyRow.natural(18, retry, showMe), 10);
    view.put(notice.view(), 14);
    view.put(score, 26);
    view.put(StudyRow.equal(4, phases.toArray(new JComponent[0])), 18);
    view.put(from, 26);
    slow.setRepeats(false);
    show(Stage.WAITING);
  }

  private void addPhase(String key, Puzzle.Phase which) {
    phases.add(StudyButton.choice(StudyTexts.get(key), () -> choose(which)));
  }

  private void choose(Puzzle.Phase which) {
    if (which == phase) return;
    phase = which;
    desk.settings().put(PHASE_KEY, which == null ? "" : which.name());
    markPhase();
    next();
  }

  private void markPhase() {
    for (int i = 0; i < phases.size(); i++) {
      phases.get(i).chosen(i == (phase == null ? 0 : phase.ordinal() + 1));
    }
  }

  private PuzzleRating rating() {
    return PuzzleRating.after(desk.settings().rank(), desk.answers().of(KIND));
  }

  /** The puzzles met before, in any of the drills. */
  static Set<String> seen(AnswerLog answers) {
    Set<String> seen = new HashSet<>();
    for (AnswerLog.Answer answer : answers.of(KIND)) seen.add(answer.game());
    for (AnswerLog.Answer answer : answers.of(RushDrill.KIND)) seen.add(answer.game());
    return seen;
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.puzzle");
  }

  @Override
  public String sign() {
    return ".XO/XO./.O.";
  }

  @Override
  public String reached() {
    if (desk.answers().of(KIND).isEmpty()) return StudyTexts.get("Study.puzzle.about");
    PuzzleRating now = rating();
    return StudyTexts.get(
        "Study.puzzle.reached",
        String.valueOf(Math.round(now.value())),
        PuzzleRating.rank(now.value()).label());
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    String kept = desk.settings().text(PHASE_KEY, "");
    phase = null;
    for (Puzzle.Phase each : Puzzle.Phase.values()) if (each.name().equals(kept)) phase = each;
    markPhase();
    score.set((int) Math.round(rating().value()));
    pool.open(this::searched);
    if (puzzle != null && (stage == Stage.ASKING || stage == Stage.JUDGING)) present();
    else next();
  }

  @Override
  public void closed() {
    open = false;
    asking.drop();
    pool.close();
    board.stop();
    board.overlay().clear();
    board.ghost(null);
  }

  /** The search went through another game, or cannot go on. */
  private void searched(Throwable failure) {
    SwingUtilities.invokeLater(
        () -> {
          if (!open || stage != Stage.WAITING) return;
          if (failure == null) {
            next();
          } else {
            ask.ask(title(), null);
            notice.failed(
                failure,
                () -> {
                  notice.hide();
                  pool.open(this::searched);
                  next();
                });
          }
        });
  }

  void next() {
    asking.drop();
    double rating = rating().value();
    Set<String> seen = seen(desk.answers());
    // One that is too easy or too hard hardly changes the rating, and beats waiting for the next.
    Optional<Puzzle> found = pool.take(rating, this::wanted, seen);
    if (open) pool.open(this::searched);
    puzzle = found.orElse(null);
    detail.setText("");
    from.setText("");
    if (puzzle == null) {
      board.ghost(null);
      ask.ask(StudyTexts.get("Study.puzzle.looking"), null);
      show(Stage.WAITING);
    } else {
      firstTry = true;
      present();
    }
  }

  private boolean wanted(Puzzle each) {
    return phase == null || each.phase() == phase;
  }

  /** For tests and pictures. */
  void ask(Puzzle own) {
    puzzle = own;
    firstTry = true;
    present();
  }

  Puzzle puzzle() {
    return puzzle;
  }

  Stage stage() {
    return stage;
  }

  private void present() {
    notice.hide();
    score.set((int) Math.round(rating().value()));
    score.note("");
    detail.setText("");
    from.setText("");
    place();
    ask.ask(
        StudyTexts.get(puzzle.isBlackToMove() ? "Study.puzzle.black" : "Study.puzzle.white"),
        puzzle.isBlackToMove());
    askedAt = System.currentTimeMillis();
    show(Stage.ASKING);
  }

  private void place() {
    board.show(puzzle.position());
    board.last(puzzle.last());
    board.ghost(puzzle.isBlackToMove());
    board.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  }

  @Override
  public void clicked(int point) {
    if (stage != Stage.ASKING || !puzzle.position().isLegal(point)) return;
    given = point;
    board.ghost(null);
    if (puzzle.right().contains(point)) {
      right();
      return;
    }
    // The move may be better than the search that made the puzzle thought: KataGo looks again.
    show(Stage.JUDGING);
    slow.restart();
    board.overlay().clear();
    board.play(point, puzzle.isBlackToMove() ? GoPosition.BLACK : GoPosition.WHITE, "1");
    asking.ask(
        job -> MoveCheck.of(desk.engine(), puzzle.query(), name(point), VISITS, job),
        check -> {
          if (check.lost() <= 1) right();
          else wrong(point, check.line(), check.lost());
        });
  }

  void stillLooking() {
    if (stage == Stage.JUDGING) ask.ask(StudyTexts.get("Study.ask.thinking"), null);
  }

  private String name(int point) {
    return StudyQuery.name(point, puzzle.game().start().width(), puzzle.game().start().height());
  }

  private void right() {
    keep(true);
    boolean best = puzzle.right().get(0) == given;
    ask.right(StudyTexts.get("Study.right"));
    detail.setText(
        StudyTexts.get(
            best ? "Study.puzzle.gap" : "Study.puzzle.alsoRight",
            name(puzzle.right().get(0)),
            String.valueOf(Math.round(puzzle.gap()))));
    done();
    playOut(best ? puzzle.line() : List.of(name(given)));
  }

  private void wrong(int point, List<String> line, double lost) {
    if (stage != Stage.JUDGING) return;
    keep(false);
    ask.wrong(StudyTexts.get("Study.puzzle.no", name(point)));
    detail.setText(
        Double.isNaN(lost)
            ? ""
            : StudyTexts.get("Study.puzzle.costs", String.valueOf(Math.round(lost))));
    show(Stage.WRONG);
    playOut(line);
  }

  private void retry() {
    if (stage != Stage.WRONG) return;
    detail.setText("");
    score.set(score.number()); // what the first try did to it is no word on this one
    place();
    ask.ask(
        StudyTexts.get(puzzle.isBlackToMove() ? "Study.puzzle.black" : "Study.puzzle.white"),
        puzzle.isBlackToMove());
    show(Stage.ASKING);
  }

  private void showMe() {
    if (stage != Stage.WRONG) return;
    detail.setText(
        StudyTexts.get(
            "Study.puzzle.gap",
            name(puzzle.right().get(0)),
            String.valueOf(Math.round(puzzle.gap()))));
    done();
    playOut(puzzle.line());
  }

  private void done() {
    from.setText(PracticeTexts.game(puzzle.game()));
    show(Stage.DONE);
  }

  private void playOut(List<String> line) {
    if (!line.isEmpty()) board.playLine(puzzle.position(), line, SHOWN, BEAT);
  }

  /** The first try counts for the rating; a later one only for learning. */
  private void keep(boolean ok) {
    if (!firstTry) return;
    firstTry = false;
    desk.answers().add(answer(KIND, puzzle, name(given), ok, System.currentTimeMillis() - askedAt));
    score.count((int) Math.round(rating().value()));
    score.note(
        StudyTexts.get(
            "Study.puzzle.its",
            String.valueOf(puzzle.rating()),
            PuzzleRating.rank(puzzle.rating()).label()));
  }

  static AnswerLog.Answer answer(String kind, Puzzle puzzle, String said, boolean ok, long millis) {
    int width = puzzle.game().start().width();
    int height = puzzle.game().start().height();
    return new AnswerLog.Answer(
        Instant.now(),
        kind,
        CanonicalPosition.of(puzzle.position()).key().toString(),
        said,
        StudyQuery.name(puzzle.right().get(0), width, height),
        ok,
        puzzle.rating(),
        0,
        "katago",
        VISITS,
        puzzle.id(),
        millis);
  }

  private void show(Stage now) {
    stage = now;
    slow.stop();
    next.setVisible(now == Stage.DONE || now == Stage.WRONG);
    retry.setVisible(now == Stage.WRONG);
    showMe.setVisible(now == Stage.WRONG);
    detail.setVisible(!detail.text().isEmpty());
    StudyPanel.refresh(view);
  }

  @Override
  public boolean typed(KeyEvent event) {
    int key = event.getKeyCode();
    if (next.isVisible() && (key == KeyEvent.VK_ENTER || key == KeyEvent.VK_SPACE)) {
      next();
      return true;
    }
    return false;
  }

  // For tests

  PuzzleScore score() {
    return score;
  }

  String said() {
    return ask.text();
  }
}
