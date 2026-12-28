package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.MoveCheck;
import featurecat.lizzie.study.StudyQuery;
import java.time.Instant;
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

  private final StudyDesk desk;
  private final StudyAsk asking = new StudyAsk(failure -> {});
  private final StudyColumn view = new StudyColumn(StudyUi.PAD);
  private final PracticeAsk ask = new PracticeAsk();
  private final StudyText word = new StudyText("", StudyUi.LARGE, true, StudyUi.TEXT);
  private final StudyText detail = StudyText.body("");
  private final StudyTally tally = new StudyTally(i -> {});
  private final StudyText losses = StudyText.muted("");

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
    view.setBorder(BorderFactory.createEmptyBorder(4, 0, 16, 0));
    view.put(word, 4);
    view.put(detail, 6);
    view.put(ask, 14);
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
  }

  @Override
  public void closed() {
    asking.drop();
    desk.hideSuggestions(this, false);
    desk.drawing().clear();
  }

  @Override
  public void boardChanged() {
    BoardHistoryNode now = desk.game().current();
    if (now == null || node == null) {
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
    if (node.next().isEmpty() && !desk.live()) {
      ask.ask(StudyTexts.get("Study.live.end"), null);
    } else {
      ask.ask(StudyTexts.get("Study.live.ask", LiveAlerts.player(desk, black)), black);
      askedAt = System.currentTimeMillis();
    }
    StudyPanel.refresh(view);
  }

  @Override
  public boolean boardClicked(int x, int y) {
    if (node == null || node != desk.game().current()) return false;
    boolean over = node.next().isEmpty() && !desk.live();
    if (over) return false;
    int point = y * desk.game().boardWidth() + x;
    if (!desk.query(node).position().isLegal(point)) return true;
    asking.drop();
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
    if (point == null) { // a pass is nobody's guess
      desk.drawing().clear();
      say("", StudyUi.TEXT, "");
      question(next);
      return;
    }
    int played = point[1] * desk.game().boardWidth() + point[0];
    long took = System.currentTimeMillis() - askedAt;
    question(next);
    if (desk.game().current() == before) {
      desk.game().show(next);
      desk.game().refreshBoard();
    }
    if (guessed == played) {
      desk.drawing().clear();
      say(StudyTexts.get("Study.live.same", name(played)), StudyUi.GREEN, "");
    } else {
      say(StudyTexts.get("Study.guess.played", name(played)), StudyUi.TEXT, "");
    }
    StudyQuery position = desk.query(before);
    asking.ask(
        job -> {
          CompletableFuture<MoveCheck> theirs =
              MoveCheck.of(desk.engine(), position, name(played), GuessDrill.VISITS, job);
          CompletableFuture<MoveCheck> own =
              guessed == played
                  ? theirs
                  : MoveCheck.of(desk.engine(), position, name(guessed), GuessDrill.VISITS, job);
          return own.thenCombine(theirs, (a, b) -> new MoveCheck[] {a, b});
        },
        both -> judged(before, guessed, played, took, both[0], both[1]));
  }

  private void judged(
      BoardHistoryNode before,
      int guessed,
      int played,
      long took,
      MoveCheck own,
      MoveCheck theirs) {
    boolean isSame = guessed == played;
    boolean good = isSame || GuessDrill.isAsGood(own, theirs);
    if (isSame) same++;
    else if (good) asGood++;
    else others++;
    judged++;
    mine += own.lost();
    this.theirs += theirs.lost();
    keep(before, guessed, played, took, good, own.lost());
    if (isSame && theirs.lost() >= COSTS && guess < 0) {
      say(
          StudyTexts.get("Study.live.same", name(played)),
          StudyUi.TEXT,
          StudyTexts.get("Study.live.costs", decimal(theirs.lost()), theirs.best()));
    }
    if (!isSame) {
      String by = decimal(Math.abs(own.lost() - theirs.lost()));
      String verdict =
          own.lost() < theirs.lost() - 0.3
              ? StudyTexts.get("Study.guess.better", name(guessed), by, name(played))
              : good
                  ? StudyTexts.get("Study.guess.asGood", name(guessed))
                  : StudyTexts.get("Study.guess.worse", name(guessed), by, name(played));
      if (guess < 0) { // no newer guess is waiting for its move
        // The ring belongs to the position of the guess: the game may be a move further by now.
        if (good && before.next().orElse(null) == desk.game().current()) {
          desk.drawing().clear().ring(guessed, StudyUi.GREEN, 0).play(desk.boardArea());
        }
        say(
            StudyTexts.get("Study.guess.played", name(played)),
            good ? StudyUi.GREEN : StudyUi.RED,
            verdict);
      }
    }
    count();
  }

  private void keep(
      BoardHistoryNode before, int guessed, int played, long took, boolean ok, double lost) {
    desk.practice()
        .answers()
        .add(
            new AnswerLog.Answer(
                Instant.now(),
                GuessDrill.KIND,
                StudyDesk.key(desk.game(), before),
                name(guessed),
                name(played),
                ok,
                before.getData().moveNumber,
                lost,
                "katago",
                GuessDrill.VISITS,
                "",
                took));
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

  String word() {
    return word.isVisible() ? word.text() : "";
  }

  String detail() {
    return detail.isVisible() ? detail.text() : "";
  }
}
