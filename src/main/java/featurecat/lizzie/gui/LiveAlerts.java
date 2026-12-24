package featurecat.lizzie.gui;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.LiveMoment;
import featurecat.lizzie.study.StudyAnswer;
import java.awt.Rectangle;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Calls the player back to a live game when it turns, or when one move decides it: a card in the
 * window, and the window's button in the task bar when another program is in front.
 */
final class LiveAlerts {
  private static final int VISITS = 200;

  /** After a call, this many moves pass before the next. */
  static final int QUIET_MOVES = 8;

  private final StudyDesk desk;
  private final Runnable guess;
  private final StudyCard card = new StudyCard();
  private final StudyAsk asking = new StudyAsk(failure -> {});
  private final StudyMarks marks;

  private BoardHistoryNode root;
  private BoardHistoryNode end;
  private boolean quiet;
  private int called;

  /** What KataGo said about the last position asked about. */
  private BoardHistoryNode known;

  private StudyAnswer answer;

  /**
   * @param guess opens "Guess the next move"
   */
  LiveAlerts(StudyDesk desk, Runnable guess) {
    this.desk = desk;
    this.guess = guess;
    this.marks = new StudyMarks(desk, this);
  }

  StudyCard card() {
    return card;
  }

  /** The window was refreshed: a move may have arrived. */
  void look() {
    if (marks.isShown()) marks.update();
    BoardHistoryNode game = desk.game().root();
    if (!desk.live() || desk.boardTaken() || game == null) {
      forget(null);
      return;
    }
    if (game != root) forget(game);
    BoardHistoryNode last = game;
    while (last.next().isPresent()) last = last.next().get();
    if (last == end) return;
    boolean joined = end == null;
    end = last;
    if (quiet) return;
    if (joined) called = last.getData().moveNumber; // what was there already is no news
    ask(last);
  }

  private void forget(BoardHistoryNode game) {
    if (root != null) {
      asking.drop();
      card.leave();
    }
    root = game;
    end = null;
    known = null;
    answer = null;
    quiet = false;
    called = 0;
  }

  /** Only the newest position matters: when moves come faster than answers, some are skipped. */
  private void ask(BoardHistoryNode node) {
    asking.drop();
    BoardHistoryNode before = node.previous().orElse(null);
    boolean knows = before != null && before == known;
    StudyAnswer had = answer;
    asking.ask(
        job -> {
          CompletableFuture<StudyAnswer> now = desk.engine().compare(desk.query(node), VISITS, job);
          CompletableFuture<StudyAnswer> then =
              knows || before == null
                  ? CompletableFuture.completedFuture(had)
                  : desk.engine().ask(desk.query(before).visits(VISITS), job);
          return then.thenCombine(now, (a, b) -> new StudyAnswer[] {a, b});
        },
        both -> {
          known = node;
          answer = both[1];
          int number = node.getData().moveNumber;
          if (number < called + QUIET_MOVES) return;
          Optional<LiveMoment> moment = LiveMoment.of(number, both[0], both[1]);
          if (moment.isPresent()) {
            String better =
                both[0] == null ? null : both[0].best().map(StudyAnswer.Move::move).orElse(null);
            call(node, moment.get(), better);
          }
        });
  }

  /**
   * @param better the move that was better than the one played last, or null
   */
  private void call(BoardHistoryNode node, LiveMoment moment, String better) {
    Rectangle window = desk.window();
    if (window == null || window.width <= 0) return;
    int number = node.getData().moveNumber;
    called = number;
    boolean black = !node.getData().blackToPlay; // who played last
    long points = Math.round(moment.points());
    card.show(
        window,
        StudyTexts.get("Study.live.key", number),
        moment.turned()
            ? StudyTexts.get("Study.live.turned", player(desk, black), points)
            : StudyTexts.get("Study.live.oneMove", player(desk, !black), points),
        StudyTexts.get(moment.turned() ? "Study.fox.see" : "Study.live.guess"),
        () -> {
          if (moment.turned()) {
            showMistake(node, better);
            return;
          }
          desk.game().show(end);
          desk.game().refreshBoard();
          guess.run();
        },
        StudyTexts.get("Study.live.quiet"),
        () -> quiet = true);
    desk.callAttention();
  }

  /** The position before it, with the move that was played and the better one. */
  private void showMistake(BoardHistoryNode node, String better) {
    int[] played = node.getData().lastMove.orElse(null);
    String name = played == null ? null : Board.convertCoordinatesToName(played[0], played[1]);
    node.previous().ifPresent(before -> marks.show(before, name, better, () -> {}));
  }

  /** The player's name in the game's record, or the colour. */
  static String player(StudyDesk desk, boolean black) {
    String name = desk.game().playerName(black);
    return name == null || name.isBlank()
        ? StudyTexts.get(black ? "Study.black" : "Study.white")
        : name;
  }
}
