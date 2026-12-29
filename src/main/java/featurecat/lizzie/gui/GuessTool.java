package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.MoveCheck;
import featurecat.lizzie.study.StudyQuery;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import javax.swing.BorderFactory;
import javax.swing.JComponent;

/**
 * "Guess the next move" of the game on the board, one click a move: of a live game before the move
 * arrives, or of any game that is loaded. The engine's moves stay hidden meanwhile, and KataGo says
 * what the guess was worth beside the move that was played.
 */
final class GuessTool implements StudyTool {
  /** A game's move that costs this much is not praised. */
  private static final double COSTS = 1;

  /** An average over fewer guesses says nothing. */
  private static final int ENOUGH = 3;

  /**
   * A guess the game has answered, with all KataGo and the answer log need of its position: the
   * board may show another game by the time KataGo knows.
   */
  private record Guess(
      BoardHistoryNode before,
      StudyQuery position,
      String key,
      String mine,
      String played,
      int point,
      long millis) {
    boolean isSame() {
      return mine.equals(played);
    }
  }

  private final StudyDesk desk;
  private final StudyAsk asking = new StudyAsk(this::failed);
  private final StudyColumn view = new StudyColumn(StudyUi.PAD);
  private final PracticeAsk ask = new PracticeAsk();
  private final StudyText word = new StudyText("", StudyUi.LARGE, true, StudyUi.TEXT);
  private final StudyText detail = StudyText.body("");
  private final StudyTally tally = new StudyTally(i -> {});
  private final StudyText losses = StudyText.muted("");
  private final StudyNotice notice;

  /** The guesses KataGo has not judged yet. */
  private final List<Guess> waiting = new ArrayList<>();

  /** The guess on show. */
  private Guess last;

  /** The position the next move is guessed in. */
  private BoardHistoryNode node;

  private int guess = -1;
  private long askedAt;
  private int same;
  private int asGood;
  private int others;
  private double mine;
  private double theirs;
  private int judged;

  GuessTool(StudyDesk desk) {
    this.desk = desk;
    this.notice = new StudyNotice(desk);
    view.setBorder(BorderFactory.createEmptyBorder(4, 0, 16, 0));
    view.put(word, 4);
    view.put(detail, 6);
    view.put(ask, 14);
    view.put(notice.view(), 14);
    view.put(tally, 26);
    view.put(losses, 12);
    count();
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.live");
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    desk.hideSuggestions(this, true);
    say("", StudyUi.TEXT, "");
    question(desk.game().current());
    askAgain();
  }

  @Override
  public void closed() {
    asking.drop();
    notice.hide();
    desk.hideSuggestions(this, false);
    desk.drawing().clear();
  }

  @Override
  public void boardChanged() {
    boolean taken = desk.boardTaken();
    desk.hideSuggestions(this, !taken); // the other mode decides that for itself
    BoardHistoryNode now = taken ? null : desk.game().current();
    if (now == null || node == null) {
      if (node != null) say("", StudyUi.TEXT, "");
      question(now);
      return;
    }
    if (guess >= 0 && node.next().isPresent()) {
      answer(node.next().get()); // the live move has arrived
    } else if (now != node) {
      desk.drawing().clear();
      say("", StudyUi.TEXT, "");
      question(now);
    }
  }

  private void question(BoardHistoryNode position) {
    node = position;
    guess = -1;
    if (node == null) return;
    boolean black = node.getData().blackToPlay;
    if (isOver()) {
      ask.ask(StudyTexts.get("Study.live.end"), null);
    } else {
      ask.ask(StudyTexts.get("Study.live.ask", LiveAlerts.player(desk, black)), black);
      askedAt = System.currentTimeMillis();
    }
    StudyPanel.refresh(view);
  }

  /** Whether no move is to come here: a live game goes on at the end of its own line only. */
  private boolean isOver() {
    return node.next().isEmpty() && !(desk.live() && node.isMainTrunk());
  }

  @Override
  public boolean boardClicked(int x, int y) {
    if (node == null || node != desk.game().current()) return false;
    if (isOver()) return false;
    int point = y * desk.game().boardWidth() + x;
    if (!desk.query(node).position().isLegal(point)) return true;
    guess = point;
    desk.drawing().clear().ring(guess, StudyUi.MARK, 0).play(desk.boardArea());
    BoardHistoryNode played = node.next().orElse(null);
    if (played != null) {
      answer(played);
    } else {
      say(
          StudyTexts.get("Study.live.yours", name(guess)),
          StudyUi.TEXT,
          StudyTexts.get(
              "Study.live.waiting", LiveAlerts.player(desk, node.getData().blackToPlay)));
    }
    return true;
  }

  /** The move that was played, and what KataGo makes of both. */
  private void answer(BoardHistoryNode next) {
    BoardHistoryNode before = node;
    int guessed = guess;
    int[] point = next.getData().lastMove.orElse(null);
    long took = System.currentTimeMillis() - askedAt;
    question(next);
    if (desk.game().current() == before) {
      desk.game().show(next);
      desk.game().refreshBoard();
    }
    if (point == null) { // a pass is nobody's guess
      desk.drawing().clear();
      say("", StudyUi.TEXT, "");
      return;
    }
    String played = name(point[1] * desk.game().boardWidth() + point[0]);
    Guess made =
        new Guess(
            before,
            desk.query(before),
            StudyDesk.key(desk.game(), before),
            name(guessed),
            played,
            guessed,
            took);
    if (made.isSame()) {
      desk.drawing().clear();
      say(StudyTexts.get("Study.live.same", played), StudyUi.GREEN, "");
    } else {
      say(StudyTexts.get("Study.guess.played", played), StudyUi.TEXT, "");
    }
    last = made;
    waiting.add(made);
    look(made);
  }

  /** Asks KataGo what the guess and the game's move are worth. */
  private void look(Guess made) {
    asking.ask(
        job -> {
          CompletableFuture<MoveCheck> theirs =
              MoveCheck.of(desk.engine(), made.position(), made.played(), GuessDrill.VISITS, job);
          CompletableFuture<MoveCheck> own =
              made.isSame()
                  ? theirs
                  : MoveCheck.of(
                      desk.engine(), made.position(), made.mine(), GuessDrill.VISITS, job);
          return own.thenCombine(theirs, (a, b) -> new MoveCheck[] {a, b});
        },
        both -> judged(made, both[0], both[1]));
  }

  private void askAgain() {
    notice.hide();
    List.copyOf(waiting).forEach(this::look);
  }

  private void failed(Throwable failure) {
    notice.failed(failure, this::askAgain);
  }

  private void judged(Guess made, MoveCheck own, MoveCheck theirs) {
    waiting.removeIf(other -> other == made);
    notice.hide();
    boolean good = made.isSame() || GuessDrill.isAsGood(own, theirs);
    if (made.isSame()) same++;
    else if (good) asGood++;
    else others++;
    judged++;
    mine += own.lost();
    this.theirs += theirs.lost();
    keep(made, good, own.lost());
    // No newer guess is on show or waits for its move, and the board is still at this game.
    if (guess < 0 && made == last && isPast(made.before())) tell(made, good, own, theirs);
    count();
  }

  private void tell(Guess made, boolean good, MoveCheck own, MoveCheck theirs) {
    if (made.isSame()) {
      if (theirs.lost() < COSTS) return;
      say(
          StudyTexts.get("Study.live.same", made.played()),
          StudyUi.TEXT,
          StudyTexts.get("Study.live.costs", decimal(theirs.lost()), theirs.best()));
      return;
    }
    String by = decimal(Math.abs(own.lost() - theirs.lost()));
    String verdict =
        own.lost() < theirs.lost() - 0.3
            ? StudyTexts.get("Study.guess.better", made.mine(), by, made.played())
            : good
                ? StudyTexts.get("Study.guess.asGood", made.mine())
                : StudyTexts.get("Study.guess.worse", made.mine(), by, made.played());
    // The ring belongs to the position of the guess: the game may be a move further by now.
    if (good && made.before().next().orElse(null) == desk.game().current()) {
      desk.drawing().clear().ring(made.point(), StudyUi.GREEN, 0).play(desk.boardArea());
    }
    say(
        StudyTexts.get("Study.guess.played", made.played()),
        good ? StudyUi.GREEN : StudyUi.RED,
        verdict);
  }

  /** Whether the board shows a later position of the same game. */
  private boolean isPast(BoardHistoryNode before) {
    if (desk.boardTaken()) return false;
    BoardHistoryNode shown = desk.game().current();
    if (shown == before) return false;
    while (shown != null && shown != before) shown = shown.previous().orElse(null);
    return shown != null;
  }

  private void keep(Guess made, boolean ok, double lost) {
    desk.practice()
        .answers()
        .add(
            new AnswerLog.Answer(
                Instant.now(),
                GuessDrill.KIND,
                made.key(),
                made.mine(),
                made.played(),
                ok,
                made.before().getData().moveNumber,
                lost,
                "katago",
                GuessDrill.VISITS,
                "",
                made.millis()));
  }

  private String name(int point) {
    return StudyQuery.name(point, desk.game().boardWidth(), desk.game().boardHeight());
  }

  private void say(String text, java.awt.Color color, String more) {
    word.setText(text, color);
    word.setVisible(!text.isEmpty());
    detail.setText(more);
    detail.setVisible(!more.isEmpty());
    StudyPanel.refresh(view);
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
    tally.setVisible(judged > 0);
    losses.setText(
        judged < ENOUGH
            ? ""
            : StudyTexts.get(
                "Study.live.losses", decimal(mine / judged), decimal(theirs / judged)));
    StudyPanel.refresh(view);
  }

  private static String decimal(double points) {
    return String.format(Locale.ROOT, "%.1f", points);
  }

  // For tests

  String asked() {
    return ask.text();
  }

  StudyNotice notice() {
    return notice;
  }

  String word() {
    return word.isVisible() ? word.text() : "";
  }

  String detail() {
    return detail.isVisible() ? detail.text() : "";
  }
}
