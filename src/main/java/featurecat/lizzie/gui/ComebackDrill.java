package featurecat.lizzie.gui;

import featurecat.lizzie.comeback.Comebacks;
import featurecat.lizzie.comeback.OldMistake;
import featurecat.lizzie.explorer.BoardSymmetry;
import featurecat.lizzie.explorer.CanonicalPosition;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Questions;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.MoveCheck;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Cursor;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.FormatStyle;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.Timer;
import org.slf4j.LoggerFactory;

/**
 * "Old mistakes": the biggest mistakes of the player's own games come back after 7, 30 and 90 days,
 * on a turned board and with the colours swapped so that only understanding helps. Once one is
 * solved, the board cuts back to the game it is from.
 */
final class ComebackDrill implements Drill {
  private static final int VISITS = 200;
  private static final int BEAT = 480;
  private static final int SHOWN = 7;

  /** How long the board shows the game of then. */
  private static final int THEN_MILLIS = 2200;

  /** A move this near the best one is as good as it. */
  private static final double GOOD = 1;

  enum Stage {
    RESTING,
    ASKING,
    JUDGING,
    WRONG,
    DONE
  }

  private final PracticeDesk desk;
  private final PracticeBoard board;
  private final Clock clock;
  private final StudyAsk asking = new StudyAsk(this::failed);
  private final StudyColumn view = new StudyColumn(StudyUi.PAD);
  private final PracticeAsk ask = new PracticeAsk();
  private final StudyText detail = StudyText.body("");
  private final StudyTally tally = new StudyTally(i -> {});
  private final StudyButton next;
  private final StudyButton retry;
  private final StudyButton showMe;
  private final StudyButton games;
  private final StudyNotice notice;
  private final Set<String> unreadable = new HashSet<>();

  private Stage stage = Stage.RESTING;
  private OldMistake mistake;

  /** The position as it was, and as it is asked about. */
  private StudyQuery then;

  private StudyQuery now;
  private StudyAnswer best;
  private boolean firstTry;
  private long askedAt;
  private Timer cut;

  ComebackDrill(PracticeDesk desk, PracticeBoard board, Clock clock) {
    this.desk = desk;
    this.board = board;
    this.clock = clock;
    this.notice = new StudyNotice(desk);
    next = StudyButton.main(StudyTexts.get("Study.next"), this::next);
    retry = StudyButton.words(StudyTexts.get("Study.retry"), this::retry);
    showMe = StudyButton.words(StudyTexts.get("Study.showMe"), this::showMe);
    games = StudyButton.plain(StudyTexts.get("Study.fox"), desk::openMyGames);
    view.setBorder(BorderFactory.createEmptyBorder(4, 0, 16, 0));
    view.put(ask, 0);
    view.put(detail, 14);
    view.put(next, 14);
    view.put(StudyRow.natural(18, retry, showMe), 10);
    view.put(games, 14);
    view.put(notice.view(), 14);
    view.put(tally, 26);
    show(Stage.RESTING);
  }

  private Comebacks comebacks() {
    return new Comebacks(
        desk.myGames().games(), desk.answers().of(Comebacks.KIND), clock.getZone());
  }

  private LocalDate today() {
    return LocalDate.now(clock);
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.back");
  }

  @Override
  public String sign() {
    return "O.X/.O./X.O";
  }

  @Override
  public String reached() {
    Comebacks comebacks = comebacks();
    int due = comebacks.on(today()).size();
    if (due > 0) return StudyTexts.get("Study.back.due", due);
    return comebacks.gone() > 0
        ? StudyTexts.get("Study.back.gone", comebacks.gone())
        : StudyTexts.get("Study.back.about");
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    if (stage == Stage.ASKING) present();
    else next();
  }

  @Override
  public void closed() {
    stopCut();
    asking.drop();
    board.stop();
    board.overlay().clear();
    board.ghost(null);
  }

  void next() {
    stopCut();
    asking.drop();
    notice.hide();
    Comebacks comebacks = comebacks();
    count(comebacks);
    mistake = null;
    for (OldMistake each : comebacks.on(today())) {
      if (unreadable.contains(each.id()) || !read(each)) continue;
      firstTry = true;
      present();
      return;
    }
    rest(comebacks);
  }

  private boolean read(OldMistake each) {
    try {
      PlayedGame game = desk.myGames().played(each.game());
      if (game != null && each.number() >= 1 && each.number() <= game.length()) {
        mistake = each;
        then = before(game, each.number());
        now = turned(then, each.id(), comebacks().standing(each).passed());
        return true;
      }
    } catch (IOException e) {
      LoggerFactory.getLogger(ComebackDrill.class)
          .warn("The game of an old mistake cannot be read", e);
    }
    unreadable.add(each.id());
    return false;
  }

  /** The position a move was played in, with the move before it, which the board rings. */
  private static StudyQuery before(PlayedGame game, int number) {
    if (number < 2) return Questions.query(game, number - 1);
    StudyQuery earlier = Questions.query(game, number - 2);
    boolean black = game.black()[number - 2];
    return black == earlier.blackToMove()
        ? earlier.play(StudyQuery.name(game.moves()[number - 2], earlier.width(), earlier.height()))
        : Questions.query(game, number - 1);
  }

  /** Every time a mistake comes back it is turned another way, and every other time recoloured. */
  static StudyQuery turned(StudyQuery position, String id, int passed) {
    List<BoardSymmetry> turns = BoardSymmetry.validFor(position.width(), position.height());
    int turn = 1 + Math.floorMod(id.hashCode() + 3 * passed, turns.size() - 1);
    return position.turned(turns.get(turn), passed % 2 == 0);
  }

  private void rest(Comebacks comebacks) {
    board.show(new GoPosition(19, 19));
    LocalDate day = comebacks.after(today());
    boolean none = comebacks.isEmpty();
    ask.ask(StudyTexts.get(none ? "Study.back.none" : "Study.back.rest"), null);
    detail.setText(
        none
            ? StudyTexts.get("Study.back.noneAbout")
            : day == null ? "" : StudyTexts.get("Study.back.nextDay", day(day)));
    show(Stage.RESTING);
    games.setVisible(none);
  }

  private void present() {
    place();
    detail.setText(points("Study.back.lost", mistake.lost()));
    askedAt = clock.millis();
    best = null;
    // Asked ahead, so that the answer is there with the click.
    asking.ask(job -> desk.engine().ask(now.visits(VISITS), job), answer -> best = answer);
    show(Stage.ASKING);
  }

  private void place() {
    board.show(now.position());
    int last = now.lastPoint();
    if (last >= 0) {
      board.overlay().ring(last, StudyUi.MARK, 0);
      board.draw();
    }
    board.ghost(now.blackToMove());
    board.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    ask.ask(
        StudyTexts.get(now.blackToMove() ? "Study.back.black" : "Study.back.white"),
        now.blackToMove());
  }

  @Override
  public void clicked(int point) {
    if (stage != Stage.ASKING || now.position().get(point) != GoPosition.EMPTY) return;
    String move = StudyQuery.name(point, now.width(), now.height());
    board.ghost(null);
    board.overlay().clear();
    board.play(point, colour(now), "1");
    show(Stage.JUDGING);
    asking.ask(
        job -> MoveCheck.of(desk.engine(), now, move, VISITS, job),
        check -> {
          if (check.lost() <= GOOD) right(move, point);
          else wrong(move, check);
        });
  }

  private static byte colour(StudyQuery position) {
    return position.blackToMove() ? GoPosition.BLACK : GoPosition.WHITE;
  }

  private void failed(Throwable failure) {
    notice.failed(
        failure,
        () -> {
          notice.hide();
          if (mistake != null) present();
        });
    show(Stage.ASKING);
  }

  private void right(String move, int point) {
    keep(move, true, 0);
    ask.right(StudyTexts.get("Study.right"));
    Comebacks.Standing standing = comebacks().standing(mistake);
    String then = StudyTexts.get("Study.back.then", day(mistake.day()), mistake.game().opponent());
    detail.setText(StudyTexts.join(then, comesBack(standing)));
    count(comebacks());
    show(Stage.DONE);
    showThen(point);
  }

  private String comesBack(Comebacks.Standing standing) {
    return standing.isGone()
        ? StudyTexts.get("Study.back.over")
        : StudyTexts.get("Study.back.next", day(standing.due()));
  }

  /** Cuts to the board of then with the mistake on it, and back to the move that is right. */
  private void showThen(int point) {
    cut =
        new Timer(
            700,
            event -> {
              board.show(then.position());
              int played = StudyQuery.point(mistake.played(), then.width(), then.height());
              if (played >= 0) {
                board.play(played, colour(then), "\u2212" + Math.round(mistake.lost()));
                board.overlay().ring(played, StudyUi.MARK, 250);
                board.draw();
              }
              cut = new Timer(THEN_MILLIS, back -> showNow(point));
              cut.setRepeats(false);
              cut.start();
            });
    cut.setRepeats(false);
    cut.start();
  }

  private void showNow(int point) {
    board.show(now.position());
    board.play(point, colour(now), "");
    board.overlay().ring(point, StudyUi.GREEN, 150);
    board.draw();
  }

  private void stopCut() {
    if (cut != null) cut.stop();
    cut = null;
  }

  private void wrong(String move, MoveCheck check) {
    keep(move, false, check.lost());
    ask.wrong(StudyTexts.get("Study.back.costs", move, lost(check.lost())));
    detail.setText(comesBack(comebacks().standing(mistake)));
    count(comebacks());
    show(Stage.WRONG);
    board.playLine(now.position(), check.line(), SHOWN, BEAT);
    board.overlay().ring(StudyQuery.point(move, now.width(), now.height()), StudyUi.MARK, 0);
    board.draw();
  }

  private void retry() {
    if (stage != Stage.WRONG) return;
    present();
  }

  private void showMe() {
    if (stage != Stage.WRONG) return;
    show(Stage.DONE);
    if (best != null) best.best().ifPresent(this::showBest);
    else {
      asking.ask(
          job -> desk.engine().ask(now.visits(VISITS), job),
          answer -> answer.best().ifPresent(this::showBest));
    }
  }

  private void showBest(StudyAnswer.Move move) {
    ask.ask(StudyTexts.get("Study.back.best", move.move()), null);
    board.playLine(now.position(), move.line(), SHOWN, BEAT);
    StudyPanel.refresh(view);
  }

  /** Only the first try counts. */
  private void keep(String move, boolean ok, double lost) {
    if (!firstTry) return;
    firstTry = false;
    desk.answers()
        .add(
            new AnswerLog.Answer(
                clock.instant(),
                Comebacks.KIND,
                CanonicalPosition.of(now.position()).key().toString(),
                move,
                best == null ? "" : best.best().map(StudyAnswer.Move::move).orElse(""),
                ok,
                comebacks().standing(mistake).passed(),
                lost,
                "katago",
                VISITS,
                mistake.id(),
                clock.millis() - askedAt));
  }

  private static String points(String key, double points) {
    return StudyTexts.get(key, String.valueOf(Math.round(points)));
  }

  /** A loss in points, with a decimal where a whole number would read as "1 points". */
  static String lost(double points) {
    return points < 1.5
        ? String.format(StudyTexts.locale(), "%.1f", points)
        : String.valueOf(Math.round(points));
  }

  static String day(LocalDate day) {
    return StudyTexts.day(day, FormatStyle.LONG, false);
  }

  private void count(Comebacks comebacks) {
    tally.setVisible(!comebacks.isEmpty());
    tally.show(
        List.of(
            new StudyTally.Count(
                comebacks.gone(), StudyTexts.get("Study.back.count.gone"), StudyUi.GREEN, null),
            new StudyTally.Count(
                comebacks.left(), StudyTexts.get("Study.back.count.left"), StudyUi.TEXT, null)));
  }

  private void show(Stage stage) {
    this.stage = stage;
    next.setVisible(stage == Stage.DONE || stage == Stage.WRONG);
    retry.setVisible(stage == Stage.WRONG);
    showMe.setVisible(stage == Stage.WRONG);
    games.setVisible(false);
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

  Stage stage() {
    return stage;
  }

  StudyQuery now() {
    return now;
  }

  String said() {
    return ask.text();
  }

  String detail() {
    return detail.text();
  }
}
