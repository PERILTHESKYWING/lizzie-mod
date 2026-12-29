package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.CanonicalPosition;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.practice.Chain;
import featurecat.lizzie.practice.Questions;
import featurecat.lizzie.practice.Reading;
import featurecat.lizzie.practice.ReadingFinder;
import featurecat.lizzie.practice.Staircase;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.MoveCheck;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * "Read ahead": moves of a real game appear on the board one by one and fade again; the player
 * keeps them in mind and answers a question about the position they lead to. Then the same moves
 * are played with real stones. Two right answers in a row make the next one a move longer.
 */
final class ReadAheadDrill implements Drill {
  static final String KIND = "read";
  static final int SHORTEST = 3;
  static final int LONGEST = 15;

  private static final int GAMES_TO_TRY = 12;
  private static final int BEAT = 950;
  private static final int REAL_BEAT = 330;

  private enum Stage {
    WAITING,
    WATCHING,
    ASKING,
    JUDGING,
    ANSWERED
  }

  private final PracticeDesk desk;
  private final PracticeBoard board;
  private final ReadingFinder finder;
  private final Random random;
  private final StudyAsk asking;
  private final StudyColumn view = new StudyColumn(StudyUi.PAD);
  private final PracticeAsk ask = new PracticeAsk();
  private final StudyText level = new StudyText("", StudyUi.HUGE, true, StudyUi.TEXT);
  private final StudyText unit = StudyText.muted("");
  private final StudyText from = StudyText.muted("");
  private final StudyRow numbers;
  private final StudyRow lives;
  private final StudyButton again;
  private final StudyButton next;
  private final List<StudyButton> numberButtons = new ArrayList<>();

  private Staircase stairs;
  private Stage stage = Stage.WAITING;
  private Reading reading;

  /** Questions made ahead of time: one the rules answer, one KataGo answers. */
  private Reading ready;

  private Reading judged;
  private boolean findingReady;
  private boolean findingJudged;
  private StudyEngine.Job judging = new StudyEngine.Job();
  private boolean engineFailed;
  private boolean watchedAgain;
  private boolean open;
  private long askedAt;
  private int given = -1;

  ReadAheadDrill(PracticeDesk desk, PracticeBoard board, Random random) {
    this.desk = desk;
    this.board = board;
    this.random = random;
    this.finder = new ReadingFinder(new Random(random.nextLong()));
    this.asking = new StudyAsk(this::judgeFailed);
    for (int i = 1; i <= Reading.MANY; i++) {
      int number = i;
      numberButtons.add(
          StudyButton.plain(i == Reading.MANY ? i + "+" : String.valueOf(i), () -> answer(number)));
    }
    numbers = StudyRow.equal(6, numberButtons.toArray(new JComponent[0]));
    lives =
        StudyRow.equal(
            8,
            StudyButton.plain(StudyTexts.get("Study.read.alive"), () -> answer(1)),
            StudyButton.plain(StudyTexts.get("Study.read.dead"), () -> answer(0)));
    again = StudyButton.plain(StudyTexts.get("Study.again"), this::again);
    next = StudyButton.main(StudyTexts.get("Study.next"), this::next);
    view.setBorder(BorderFactory.createEmptyBorder(4, 0, 16, 0));
    view.put(ask, 0);
    view.put(numbers, 14);
    view.put(lives, 14);
    view.put(next, 14);
    view.put(again, 10);
    view.put(level, 34);
    view.put(unit, 2);
    view.put(from, 30);
    show(Stage.WAITING);
  }

  private Staircase stairs() {
    if (stairs == null) {
      stairs = new Staircase(SHORTEST, LONGEST);
      for (AnswerLog.Answer answer : desk.answers().of(KIND)) {
        stairs.answer(answer.level(), answer.ok());
      }
    }
    return stairs;
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.read");
  }

  @Override
  public String sign() {
    return ".x./oO./.xo";
  }

  @Override
  public String reached() {
    int moves = stairs().reached();
    return moves == 0
        ? StudyTexts.get("Study.read.about")
        : StudyTexts.get("Study.read.reached", moves);
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    showLevel();
    if (reading == null || stage == Stage.ANSWERED) next();
    else present();
  }

  @Override
  public void closed() {
    open = false;
    asking.drop();
    judging.cancel();
    judging = new StudyEngine.Job();
    findingJudged = false;
    board.stop();
    board.overlay().clear();
    board.ghost(null);
  }

  Reading reading() {
    return reading;
  }

  // Finding questions

  /** The next question, or a wait for it. */
  private void next() {
    asking.drop();
    engineFailed = false; // it gets another chance with every question
    int length = stairs().level();
    if (judged != null && judged.length() != length) judged = null;
    if (ready != null && ready.length() != length) ready = null;
    boolean ask = judged != null && (ready == null || random.nextBoolean());
    reading = ask ? judged : ready;
    if (ask) judged = null;
    else ready = null;
    if (reading == null) show(Stage.WAITING);
    else present();
    prepare();
  }

  private void prepare() {
    int length = stairs().level();
    if (ready == null && !findingReady) {
      findingReady = true;
      find(length, GAMES_TO_TRY)
          .whenComplete((found, failure) -> SwingUtilities.invokeLater(() -> found(found)));
    }
    if (judged == null && !findingJudged && !engineFailed) {
      findingJudged = true;
      StudyEngine.Job job = judging;
      judge(length, 6, job)
          .whenComplete(
              (found, failure) ->
                  SwingUtilities.invokeLater(
                      () -> {
                        if (job != judging) return;
                        findingJudged = false;
                        engineFailed = failure != null;
                        if (found != null) judged = found.orElse(null);
                        if (judged != null && stage == Stage.WAITING) next();
                      }));
    }
  }

  private void found(Optional<Reading> found) {
    findingReady = false;
    ready = found == null ? null : found.orElse(null);
    if (!open || stage != Stage.WAITING) return;
    if (ready != null) next();
    else if (found != null) prepare(); // nothing of this length in those games: on to others
  }

  /** Looks through games until one has a question of this length. */
  private CompletableFuture<Optional<Reading>> find(int length, int games) {
    return desk.games()
        .next(info -> true, 60)
        .thenApplyAsync(game -> finder.find(game, length), desk.games().thread())
        .thenCompose(
            found ->
                found.isPresent() || games <= 1
                    ? CompletableFuture.completedFuture(found)
                    : find(length, games - 1));
  }

  private CompletableFuture<Optional<Reading>> judge(int length, int games, StudyEngine.Job job) {
    return desk.games()
        .next(info -> true, 60)
        .thenComposeAsync(
            game -> finder.judged(game, length, desk.engine(), job), desk.games().thread())
        .thenCompose(
            found ->
                found.isPresent() || games <= 1
                    ? CompletableFuture.completedFuture(found)
                    : judge(length, games - 1, job));
  }

  // Showing one

  /** The position, then its moves as stones that fade. */
  private void present() {
    given = -1;
    watchedAgain = false;
    board.show(reading.before());
    watch();
  }

  private void watch() {
    show(Stage.WATCHING);
    StudyBoard drawing = board.overlay().clear();
    int at = 500;
    int number = 1;
    boolean black = reading.blackFirst();
    for (int point : reading.moves()) {
      drawing.imagine(point, black, String.valueOf(number++), at, BEAT - 420);
      black = !black;
      at += BEAT;
    }
    if (board.getWidth() == 0) question(); // not on the screen, such as in tests
    else board.draw(this::question);
  }

  private void question() {
    if (stage != Stage.WATCHING) return;
    board.overlay().clear();
    if (reading.mark() >= 0) {
      Chain chain = Chain.at(board.position(), reading.mark());
      board.overlay().triangles(chain.stones(), chain.colour() == GoPosition.BLACK, 0);
      board.draw();
    }
    askedAt = System.currentTimeMillis();
    boolean point = reading.kind() == Reading.Kind.CAPTURED || reading.kind() == Reading.Kind.NEXT;
    board.ghost(reading.kind() == Reading.Kind.NEXT ? blackNext() : null);
    board.setCursor(
        java.awt.Cursor.getPredefinedCursor(
            point ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
    show(Stage.ASKING);
  }

  private boolean blackNext() {
    return reading.after().isBlackToMove();
  }

  private void again() {
    if (stage == Stage.ASKING) {
      watchedAgain = true;
      board.ghost(null);
      watch();
    } else if (stage == Stage.ANSWERED) {
      replay();
    }
  }

  @Override
  public void clicked(int point) {
    if (stage != Stage.ASKING) return;
    if (reading.kind() == Reading.Kind.CAPTURED) {
      // A click on empty wood is a slip of the hand unless a stone was taken there.
      if (board.position().get(point) == GoPosition.EMPTY && !reading.points().contains(point)) {
        return;
      }
      answer(point);
    } else if (reading.kind() == Reading.Kind.NEXT) {
      if (reading.after().get(point) != GoPosition.EMPTY) {
        ask.ask(StudyTexts.get("Study.read.taken"), blackNext());
        return;
      }
      if (!reading.after().isLegal(point)) return;
      if (reading.isRight(point)) answer(point);
      else judge(point);
    }
  }

  /** A move the engine did not look at for long: it says how much that one loses. */
  private void judge(int point) {
    given = point;
    show(Stage.JUDGING);
    StudyQuery now = Questions.query(reading.game(), reading.from() + reading.length());
    String name = StudyQuery.name(point, now.width(), now.height());
    asking.ask(
        job -> MoveCheck.of(desk.engine(), now, name, 60, job),
        check -> answered(point, check.lost() <= 1.0));
  }

  private void judgeFailed(Throwable failure) {
    if (stage == Stage.JUDGING) answered(given, false);
  }

  void answer(int answer) {
    if (stage == Stage.ASKING) answered(answer, reading.isRight(answer));
  }

  private void answered(int answer, boolean ok) {
    given = answer;
    int was = stairs().level();
    boolean counts = ok ? !watchedAgain : true;
    if (counts) {
      GoPosition after = reading.after();
      desk.answers()
          .add(
              new AnswerLog.Answer(
                  Instant.now(),
                  KIND,
                  CanonicalPosition.of(after).key().toString(),
                  reading.kind() + ":" + answer,
                  right(),
                  ok,
                  reading.length(),
                  0,
                  reading.kind().ordinal() >= Reading.Kind.ALIVE.ordinal() ? "katago" : "",
                  0,
                  reading.game().id(),
                  System.currentTimeMillis() - askedAt));
      stairs().answer(reading.length(), ok);
    }
    board.ghost(null);
    board.setCursor(java.awt.Cursor.getDefaultCursor());
    String words = verdict(ok);
    if (ok) ask.right(words);
    else ask.wrong(words);
    show(Stage.ANSWERED);
    if (stairs().level() != was) prepare();
    replay();
  }

  private String right() {
    return switch (reading.kind()) {
      case CAPTURED, NEXT ->
          reading.points().stream()
              .sorted()
              .map(p -> StudyQuery.name(p, 19, 19))
              .collect(java.util.stream.Collectors.joining(" "));
      case LIBERTIES, ALIVE -> String.valueOf(reading.number());
    };
  }

  private String verdict(boolean ok) {
    if (ok) return StudyTexts.get("Study.right");
    return switch (reading.kind()) {
      case CAPTURED -> StudyTexts.get("Study.read.notCaptured");
      case LIBERTIES ->
          StudyTexts.get(
              "Study.read.count",
              reading.number() == Reading.MANY ? Reading.MANY + "+" : "" + reading.number());
      case ALIVE ->
          StudyTexts.get(reading.number() == 1 ? "Study.read.itLives" : "Study.read.itDies");
      case NEXT -> StudyTexts.get("Study.read.better", right().replace(" ", ", "));
    };
  }

  /** The moves again, with real stones. */
  private void replay() {
    board.show(reading.before());
    List<Byte> colours = new ArrayList<>();
    for (int i = 0; i < reading.length(); i++) {
      colours.add(reading.game().colour(reading.from() + i));
    }
    board.playOut(reading.moves(), colours, REAL_BEAT, this::point);
  }

  /** What was asked about, on the position now on the board. */
  private void point() {
    if (stage != Stage.ANSWERED) return;
    StudyBoard drawing = board.overlay().clear();
    switch (reading.kind()) {
      case CAPTURED -> {}
      case LIBERTIES -> {
        Chain chain = Chain.at(board.position(), reading.mark());
        int at = 0;
        for (int liberty : chain.liberties()) { // one by one, to count along
          drawing.squares(java.util.Set.of(liberty), StudyUi.SURFACE, at);
          at += 160;
        }
      }
      case ALIVE -> {
        Chain chain = Chain.at(board.position(), reading.mark());
        drawing.area(chain.stones(), reading.number() == 1 ? StudyUi.GREEN : StudyUi.RED, 0);
      }
      case NEXT -> {
        for (int right : reading.points()) drawing.stone(right, blackNext(), "", 0);
        if (!reading.points().contains(given)) drawing.ring(given, StudyUi.MARK, 160);
      }
    }
    if (!drawing.isEmpty()) board.draw();
  }

  // The column

  private void showLevel() {
    level.setText(String.valueOf(stairs().level()));
    unit.setText(StudyTexts.get("Study.read.moves"));
  }

  private void show(Stage now) {
    stage = now;
    switch (now) {
      case WAITING -> ask.ask(StudyTexts.get("Study.read.looking"), null);
      case WATCHING -> ask.ask(StudyTexts.get("Study.read.watch"), reading.blackFirst());
      case ASKING ->
          ask.ask(
              question(reading.kind()), reading.kind() == Reading.Kind.NEXT ? blackNext() : null);
      case JUDGING, ANSWERED -> {}
    }
    boolean asks = now == Stage.ASKING;
    numbers.setVisible(asks && reading.kind() == Reading.Kind.LIBERTIES);
    lives.setVisible(asks && reading.kind() == Reading.Kind.ALIVE);
    next.setVisible(now == Stage.ANSWERED);
    again.setVisible(asks || now == Stage.ANSWERED);
    from.setText(now == Stage.ANSWERED ? PracticeTexts.game(reading.game()) : "");
    showLevel();
    StudyPanel.refresh(view);
  }

  private static String question(Reading.Kind kind) {
    return StudyTexts.get(
        switch (kind) {
          case CAPTURED -> "Study.read.askCaptured";
          case LIBERTIES -> "Study.read.askLiberties";
          case ALIVE -> "Study.read.askAlive";
          case NEXT -> "Study.read.askNext";
        });
  }

  @Override
  public boolean typed(KeyEvent event) {
    int key = event.getKeyCode();
    if (stage == Stage.ANSWERED && (key == KeyEvent.VK_ENTER || key == KeyEvent.VK_SPACE)) {
      next();
      return true;
    }
    if (stage != Stage.ASKING || reading.kind() != Reading.Kind.LIBERTIES) return false;
    int number = event.getKeyChar() - '0';
    if (number < 1 || number > 9) return false;
    answer(Math.min(number, Reading.MANY));
    return true;
  }
}
