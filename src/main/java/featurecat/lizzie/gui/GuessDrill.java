package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.CanonicalPosition;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Questions;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.MoveCheck;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Cursor;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * "Guess the move": a game is played through from the winner's side. The player says each of the
 * winner's moves before it falls, and KataGo says what a different move is worth, so that one as
 * good as the game's counts too.
 */
final class GuessDrill implements Drill {
  static final String KIND = "guess";
  private static final int FIRST = 8;
  static final int VISITS = 100;
  private static final int REPLY = 900;

  /** A move that loses no more than this against the best one is as good as any. */
  private static final double AS_GOOD = 1;

  enum Stage {
    WAITING,
    ASKING,
    SHOWING,
    OVER
  }

  /**
   * @param at the moves played before it
   */
  private record Guess(int at, int point, long millis) {}

  private final PracticeDesk desk;
  private final PracticeBoard board;
  private final StudyAsk asking = new StudyAsk(this::failed);
  private final StudyColumn view = new StudyColumn(StudyUi.PAD);
  private final PracticeAsk ask = new PracticeAsk();
  private final StudyText detail = StudyText.body("");
  private final StudyText players = new StudyText("", StudyUi.LARGE, true, StudyUi.TEXT);
  private final StudyText place = StudyText.muted("");
  private final StudyTally tally = new StudyTally(i -> {});
  private final StudyText losses = StudyText.muted("");
  private final StudyButton next;
  private final StudyButton another;
  private final StudyButton why;
  private final StudyNotice notice;
  private final Timer reply;

  private Stage stage = Stage.WAITING;
  private PlayedGame game;
  private boolean black;
  private int moves;
  private boolean open;
  private Guess guess;

  /** The guess on show has been counted. */
  private boolean counted;

  private List<String> line = List.of();
  private long askedAt;
  private int same;
  private int asGood;
  private int others;
  private double mine;
  private double theirs;
  private int judged;

  GuessDrill(PracticeDesk desk, PracticeBoard board) {
    this.desk = desk;
    this.board = board;
    this.notice = new StudyNotice(desk);
    next = StudyButton.main(StudyTexts.get("Study.next"), this::goOn);
    why = StudyButton.words(StudyTexts.get("Study.guess.why"), this::showWhy);
    another = StudyButton.words(StudyTexts.get("Study.guess.another"), this::newGame);
    reply = new Timer(REPLY, event -> reply());
    reply.setRepeats(false);
    view.setBorder(BorderFactory.createEmptyBorder(4, 0, 16, 0));
    view.put(ask, 0);
    view.put(detail, 14);
    view.put(next, 14);
    view.put(StudyRow.natural(18, why), 10);
    view.put(notice.view(), 14);
    view.put(tally, 26);
    view.put(losses, 12);
    view.put(players, 30);
    view.put(place, 4);
    view.put(StudyRow.natural(18, another), 12);
    show(Stage.WAITING);
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.guess");
  }

  @Override
  public String sign() {
    return "O../.Xx/.O.";
  }

  @Override
  public String reached() {
    return SenteDrill.right(desk.answers().of(KIND), StudyTexts.get("Study.guess.about"));
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    if (game == null || stage == Stage.WAITING) {
      newGame();
    } else if (stage == Stage.SHOWING && counted) {
      reply(); // the move is known by now
    } else {
      Guess made = stage == Stage.SHOWING ? guess : null;
      question();
      if (made != null) clicked(made.point()); // KataGo had not said yet what it is worth
    }
  }

  @Override
  public void closed() {
    open = false;
    reply.stop();
    asking.drop();
    board.stop();
    board.overlay().clear();
    board.ghost(null);
  }

  private void newGame() {
    reply.stop();
    asking.drop();
    notice.hide();
    game = null;
    ask.ask(StudyTexts.get("Study.practice.waiting"), null);
    show(Stage.WAITING);
    desk.games()
        .next(info -> PlayerRatings.outcome(info.result()) != 0 && info.handicap() == 0, 80)
        .whenComplete(
            (found, failure) ->
                SwingUtilities.invokeLater(
                    () -> {
                      if (open && stage == Stage.WAITING && found != null) start(found);
                    }));
  }

  /** Plays {@code found} through from the winner's side. */
  void start(PlayedGame found) {
    game = found;
    black = PlayerRatings.outcome(found.info().result()) >= 0;
    moves = FIRST;
    while (moves < game.length() && game.black()[moves] != black) moves++;
    same = 0;
    asGood = 0;
    others = 0;
    mine = 0;
    theirs = 0;
    judged = 0;
    players.setText(PracticeTexts.game(game));
    count();
    question();
  }

  /** What happens after the guess instead. */
  private void showWhy() {
    if (stage != Stage.SHOWING || line.isEmpty()) return;
    board.playLine(game.after(moves), line, PuzzleDrill.SHOWN, PuzzleDrill.BEAT);
  }

  private void question() {
    guess = null;
    counted = false;
    line = List.of();
    notice.hide();
    board.show(game.after(moves));
    if (moves >= game.length()) {
      over();
      return;
    }
    int last = moves == 0 ? GoPosition.PASS : game.moves()[moves - 1];
    board.last(last);
    if (game.moves()[moves] < 0) {
      over();
      return;
    }
    board.ghost(black);
    board.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    ask.ask(StudyTexts.get("Study.guess.ask", player()), black);
    detail.setText("");
    place.setText(StudyTexts.get("Study.guess.move", moves + 1));
    askedAt = System.currentTimeMillis();
    show(Stage.ASKING);
    // Asked ahead, so the answer is there with the click.
    asking.ask(job -> desk.engine().ask(query().visits(VISITS), job), ready -> {});
  }

  private void over() {
    ask.ask(StudyTexts.get("Study.guess.over"), null);
    detail.setText("");
    board.ghost(null);
    show(Stage.OVER);
  }

  private String player() {
    String name = black ? game.info().blackPlayer() : game.info().whitePlayer();
    return name.isBlank() ? StudyTexts.get(black ? "Study.black" : "Study.white") : name;
  }

  private StudyQuery query() {
    return Questions.query(game, moves);
  }

  @Override
  public void clicked(int point) {
    if (stage != Stage.ASKING || !game.after(moves).isLegal(point)) return;
    guess = new Guess(moves, point, System.currentTimeMillis() - askedAt);
    int played = game.moves()[moves];
    board.ghost(null);
    board.overlay().clear();
    board.play(played, game.colour(moves), "");
    show(Stage.SHOWING);
    if (isSame(guess)) {
      ask.right(StudyTexts.get("Study.guess.same"));
    } else {
      board.overlay().ring(point, StudyUi.MARK, 0);
      board.draw();
      ask.ask(StudyTexts.get("Study.guess.played", name(played)), black);
    }
    look();
  }

  private boolean isSame(Guess guess) {
    return guess.point() == game.moves()[guess.at()];
  }

  /** Asks KataGo what the guess and the game's move are worth. */
  private void look() {
    Guess made = guess;
    String played = name(game.moves()[made.at()]);
    StudyQuery position = query();
    asking.ask(
        job -> {
          CompletableFuture<MoveCheck> theirs =
              MoveCheck.of(desk.engine(), position, played, VISITS, job);
          CompletableFuture<MoveCheck> own =
              isSame(made)
                  ? theirs
                  : MoveCheck.of(desk.engine(), position, name(made.point()), VISITS, job);
          return own.thenCombine(theirs, (a, b) -> new MoveCheck[] {a, b});
        },
        both -> judged(made, both[0], both[1]));
  }

  /** KataGo cannot say: the game's own move counts all the same, another one can be asked again. */
  private void failed(Throwable failure) {
    if (stage != Stage.SHOWING || counted) return;
    if (isSame(guess)) {
      judged(guess, null, null);
      return;
    }
    notice.failed(
        failure,
        () -> {
          notice.hide();
          look();
        });
  }

  private String name(int point) {
    return StudyQuery.name(point, game.start().width(), game.start().height());
  }

  /**
   * KataGo's word on both moves, null when it cannot say. The game may be a move further by then;
   * the guess counts all the same.
   */
  private void judged(Guess made, MoveCheck own, MoveCheck played) {
    boolean isSame = isSame(made);
    boolean good = isSame || isAsGood(own, played);
    if (isSame) same++;
    else if (good) asGood++;
    else others++;
    if (own != null) {
      judged++;
      mine += own.lost();
      theirs += played.lost();
    }
    keep(made, good, own == null ? 0 : own.lost());
    count();
    if (stage != Stage.SHOWING || made != guess) {
      show(stage);
      return;
    }
    counted = true;
    if (!isSame) {
      String said = name(made.point());
      String theirs = name(game.moves()[made.at()]);
      String by = decimal(Math.abs(own.lost() - played.lost()));
      if (own.lost() < played.lost() - 0.3) {
        ask.right(StudyTexts.get("Study.guess.better", said, by, theirs));
      } else if (good) {
        ask.right(StudyTexts.get("Study.guess.asGood", said));
      } else {
        line = own.line();
        ask.wrong(StudyTexts.get("Study.guess.worse", said, by, theirs));
      }
    }
    if (isSame && open) reply.restart();
    else show(Stage.SHOWING);
  }

  /** Whether a guess is as good as what was played, or good enough by itself. */
  static boolean isAsGood(MoveCheck own, MoveCheck played) {
    return own.lost() <= Math.max(AS_GOOD, played.lost());
  }

  private void keep(Guess made, boolean ok, double lost) {
    GoPosition before = game.after(made.at());
    desk.answers()
        .add(
            new AnswerLog.Answer(
                Instant.now(),
                KIND,
                CanonicalPosition.of(before).key().toString(),
                name(made.point()),
                name(game.moves()[made.at()]),
                ok,
                made.at(),
                lost,
                "katago",
                VISITS,
                game.id(),
                made.millis()));
  }

  private void count() {
    tally.show(
        List.of(
            new StudyTally.Count(
                same, StudyTexts.get("Study.guess.count.same"), StudyUi.GREEN, null),
            new StudyTally.Count(
                asGood, StudyTexts.get("Study.guess.count.asGood"), StudyUi.TEXT, null),
            new StudyTally.Count(
                others, StudyTexts.get("Study.guess.count.other"), StudyUi.RED, null)));
    losses.setText(
        judged == 0
            ? ""
            : StudyTexts.get(
                "Study.guess.losses", decimal(mine / judged), player(), decimal(theirs / judged)));
  }

  private static String decimal(double points) {
    return String.format(Locale.ROOT, "%.1f", points);
  }

  /** The other side's move, then the next question. */
  private void goOn() {
    if (stage == Stage.SHOWING) reply();
    else if (stage == Stage.OVER) newGame();
  }

  private void reply() {
    reply.stop();
    if (stage != Stage.SHOWING) return;
    moves++;
    while (moves < game.length() && game.black()[moves] != black) moves++;
    question();
  }

  private void show(Stage now) {
    stage = now;
    next.setVisible(now == Stage.OVER || now == Stage.SHOWING && !isSame(guess));
    why.setVisible(now == Stage.SHOWING && !line.isEmpty());
    boolean playing = game != null;
    tally.setVisible(playing);
    losses.setVisible(playing && !losses.text().isEmpty());
    players.setVisible(playing);
    place.setVisible(playing);
    detail.setVisible(!detail.text().isEmpty());
    StudyPanel.refresh(view);
  }

  @Override
  public boolean typed(KeyEvent event) {
    int key = event.getKeyCode();
    if (next.isVisible() && (key == KeyEvent.VK_ENTER || key == KeyEvent.VK_SPACE)) {
      goOn();
      return true;
    }
    return false;
  }

  // For tests

  StudyButton why() {
    return why;
  }

  StudyNotice notice() {
    return notice;
  }

  Stage stage() {
    return stage;
  }

  int moves() {
    return moves;
  }

  List<StudyTally.Count> counts() {
    return tally.counts();
  }

  String said() {
    return ask.text();
  }
}
