package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.CanonicalPosition;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Questions;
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

  private final PracticeDesk desk;
  private final PracticeBoard board;
  private final StudyAsk asking = new StudyAsk(failure -> judged(null, null));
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
  private final Timer reply;

  private Stage stage = Stage.WAITING;
  private PlayedGame game;
  private boolean black;
  private int moves;
  private boolean open;
  private int guess = -1;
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
    if (game == null || stage == Stage.WAITING) newGame();
    else question();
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
    game = null;
    ask.ask(StudyTexts.get("Study.practice.waiting"), null);
    show(Stage.WAITING);
    desk.games()
        .next(info -> !info.result().isEmpty() && info.handicap() == 0, 80)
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
    black = !found.info().result().toUpperCase(Locale.ROOT).startsWith("W");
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
    guess = -1;
    line = List.of();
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
    if (stage != Stage.ASKING || board.position().get(point) != GoPosition.EMPTY) return;
    guess = point;
    int played = game.moves()[moves];
    board.ghost(null);
    board.overlay().clear();
    board.play(played, game.colour(moves), "");
    show(Stage.SHOWING);
    if (guess == played) {
      ask.right(StudyTexts.get("Study.guess.same"));
    } else {
      board.overlay().ring(guess, StudyUi.MARK, 0);
      board.draw();
      ask.ask(StudyTexts.get("Study.guess.played", name(played)), black);
    }
    StudyQuery position = query();
    asking.ask(
        job -> {
          CompletableFuture<MoveCheck> theirs =
              MoveCheck.of(desk.engine(), position, name(played), VISITS, job);
          CompletableFuture<MoveCheck> own =
              guess == played
                  ? theirs
                  : MoveCheck.of(desk.engine(), position, name(guess), VISITS, job);
          return own.thenCombine(theirs, (a, b) -> new MoveCheck[] {a, b});
        },
        both -> judged(both[0], both[1]));
  }

  private String name(int point) {
    return StudyQuery.name(point, game.start().width(), game.start().height());
  }

  /** KataGo's word on both moves; null when it cannot say. */
  private void judged(MoveCheck own, MoveCheck played) {
    if (stage != Stage.SHOWING) return;
    boolean isSame = guess == game.moves()[moves];
    boolean good = isSame || own != null && isAsGood(own, played);
    if (isSame) same++;
    else if (good) asGood++;
    else others++;
    if (own != null) {
      judged++;
      mine += own.lost();
      theirs += played.lost();
    }
    keep(good, own == null ? 0 : own.lost());
    if (!isSame && own != null) {
      int point = game.moves()[moves];
      String by = decimal(Math.abs(own.lost() - played.lost()));
      if (own.lost() < played.lost() - 0.3) {
        ask.right(StudyTexts.get("Study.guess.better", name(guess), by, name(point)));
      } else if (good) {
        ask.right(StudyTexts.get("Study.guess.asGood", name(guess)));
      } else {
        line = own.line();
        ask.wrong(StudyTexts.get("Study.guess.worse", name(guess), by, name(point)));
      }
    }
    count();
    if (isSame && open) reply.restart();
    else show(Stage.SHOWING);
  }

  /** Whether a guess is as good as what was played, or good enough by itself. */
  static boolean isAsGood(MoveCheck own, MoveCheck played) {
    return own.lost() <= Math.max(AS_GOOD, played.lost());
  }

  private void keep(boolean ok, double lost) {
    GoPosition before = game.after(moves);
    desk.answers()
        .add(
            new AnswerLog.Answer(
                Instant.now(),
                KIND,
                CanonicalPosition.of(before).key().toString(),
                name(guess),
                name(game.moves()[moves]),
                ok,
                moves,
                lost,
                "katago",
                VISITS,
                game.id(),
                System.currentTimeMillis() - askedAt));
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
    asking.drop();
    moves++;
    while (moves < game.length() && game.black()[moves] != black) moves++;
    question();
  }

  private void show(Stage now) {
    stage = now;
    next.setVisible(now == Stage.OVER || now == Stage.SHOWING && guess != game.moves()[moves]);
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
