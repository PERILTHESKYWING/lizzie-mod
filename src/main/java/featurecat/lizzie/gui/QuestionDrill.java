package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.CanonicalPosition;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyEngine;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * A drill whose questions KataGo prepares: asks one, takes the answer, shows what is true, and has
 * the next one or two ready by then.
 */
abstract class QuestionDrill<Q> implements Drill {
  enum Stage {
    WAITING,
    ASKING,
    ANSWERED
  }

  /** Questions kept ready, or being looked for at the same time: KataGo likes company. */
  private static final int AHEAD = 4;

  final PracticeDesk desk;
  final PracticeBoard board;
  final PracticeAsk ask = new PracticeAsk();
  final StudyColumn view = new StudyColumn(StudyUi.PAD);
  final StudyText detail = StudyText.body("");
  final StudyButton next;
  private final StudyText from = StudyText.muted("");
  private final StudyNotice notice;
  private final Deque<Q> ready = new ArrayDeque<>();
  private StudyEngine.Job job = new StudyEngine.Job();
  private int finding;
  private boolean open;
  private long askedAt;
  private Stage stage = Stage.WAITING;
  private Q question;

  QuestionDrill(PracticeDesk desk, PracticeBoard board) {
    this.desk = desk;
    this.board = board;
    this.notice = new StudyNotice(desk);
    this.next = StudyButton.main(StudyTexts.get("Study.next"), this::next);
    view.setBorder(BorderFactory.createEmptyBorder(4, 0, 16, 0));
  }

  /** Puts the drill's own controls between the question and what follows it. */
  final void build(JComponent... controls) {
    view.put(ask, 0);
    for (JComponent control : controls) view.put(control, 14);
    view.put(detail, 14);
    view.put(next, 14);
    view.put(notice.view(), 14);
    view.put(from, 30);
    show(Stage.WAITING);
  }

  // What each drill says

  /** Its name in the answer log. */
  abstract String kind();

  /** Looks for a question; empty when there was nothing clear to ask. */
  abstract CompletableFuture<Optional<Q>> find(StudyEngine.Job job);

  abstract PlayedGame game(Q question);

  /** The position the question is about, for the answer log. */
  abstract GoPosition position(Q question);

  /** Puts the question on the board and into {@link #ask}. */
  abstract void present(Q question);

  /** The controls follow the stage. */
  abstract void controls(Stage stage);

  /** What is said while the next question is being made. */
  String waiting() {
    return StudyTexts.get("Study.practice.waiting");
  }

  // The course of it

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    if (question != null && stage == Stage.ASKING) {
      present(question);
      return;
    }
    next();
  }

  @Override
  public void closed() {
    open = false;
    job.cancel();
    job = new StudyEngine.Job();
    finding = 0;
    board.stop();
    board.overlay().clear();
    board.hide(java.util.Set.of());
    board.ghost(null);
  }

  final Q question() {
    return question;
  }

  final Stage stage() {
    return stage;
  }

  /** Tests and the picture harness hand in their own question. */
  final void ask(Q own) {
    notice.hide();
    question = own;
    detail.setText("");
    from.setText("");
    askedAt = System.currentTimeMillis();
    show(Stage.ASKING);
    present(own);
  }

  void next() {
    notice.hide();
    Q made = ready.poll();
    if (made == null) {
      question = null;
      show(Stage.WAITING);
      ask.ask(waiting(), null);
      detail.setText("");
      from.setText("");
    } else {
      ask(made);
    }
    prepare();
  }

  private void prepare() {
    StudyEngine.Job asked = job;
    while (open && finding + ready.size() < AHEAD) {
      finding++;
      find(asked)
          .whenComplete(
              (found, failure) -> SwingUtilities.invokeLater(() -> found(asked, found, failure)));
    }
  }

  private void found(StudyEngine.Job asked, Optional<Q> found, Throwable failure) {
    if (asked != job) return;
    finding--;
    if (failure != null) {
      job.cancel(); // the others would fail the same way
      job = new StudyEngine.Job();
      finding = 0;
      if (question == null) {
        ask.ask(title(), null);
        notice.failed(
            failure,
            () -> {
              notice.hide();
              next();
            });
      }
      return;
    }
    found.ifPresent(ready::add);
    if (question == null && !ready.isEmpty()) next();
    else prepare();
  }

  /**
   * The player answered.
   *
   * @param off how far off it was, in the drill's own measure
   */
  final void answered(String said, String truth, boolean ok, double off, String words) {
    if (stage != Stage.ASKING) return;
    PlayedGame game = game(question);
    desk.answers()
        .add(
            new AnswerLog.Answer(
                Instant.now(),
                kind(),
                CanonicalPosition.of(position(question)).key().toString(),
                said,
                truth,
                ok,
                level(),
                off,
                "katago",
                0,
                game.id(),
                System.currentTimeMillis() - askedAt));
    if (ok) ask.right(words);
    else ask.wrong(words);
    from.setText(PracticeTexts.game(game));
    show(Stage.ANSWERED);
  }

  /** How hard the question was, for the answer log. */
  int level() {
    return 0;
  }

  private void show(Stage now) {
    stage = now;
    next.setVisible(now == Stage.ANSWERED);
    controls(now);
    StudyPanel.refresh(view);
  }

  @Override
  public boolean typed(KeyEvent event) {
    int key = event.getKeyCode();
    if (stage == Stage.ANSWERED && (key == KeyEvent.VK_ENTER || key == KeyEvent.VK_SPACE)) {
      next();
      return true;
    }
    return false;
  }
}
