package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Questions;
import featurecat.lizzie.practice.SenteQuestion;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.Region;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.Tenuki;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * "Sente or gote": a move of a real game is played; does it have to be answered? Then the board
 * shows what happens when it is not, or where the bigger move is.
 */
final class SenteDrill extends QuestionDrill<SenteQuestion> {
  static final String KIND = "sente";
  private static final int RECENT = 20;

  /** Fewer answers than this say nothing about the player. */
  private static final int FEW = 5;

  private static final int BEAT = 420;

  private final Questions questions;
  private final StudyRow choices;

  SenteDrill(PracticeDesk desk, PracticeBoard board, Questions questions) {
    super(desk, board);
    this.questions = questions;
    choices =
        StudyRow.equal(
            8,
            StudyButton.plain(StudyTexts.get("Study.sente"), () -> answer(true)),
            StudyButton.plain(StudyTexts.get("Study.gote"), () -> answer(false)));
    build(choices);
  }

  @Override
  String kind() {
    return KIND;
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.senteGote");
  }

  @Override
  public String sign() {
    return ".O./OX./.oO";
  }

  @Override
  public String reached() {
    return right(desk.answers().of(KIND), StudyTexts.get("Study.senteGote.about"));
  }

  /** "17 of the last 20 right", or {@code before} while there are only a few answers. */
  static String right(List<AnswerLog.Answer> all, String before) {
    if (all.size() < FEW) return before;
    List<AnswerLog.Answer> last = all.subList(Math.max(0, all.size() - RECENT), all.size());
    long right = last.stream().filter(AnswerLog.Answer::ok).count();
    return StudyTexts.get("Study.practice.right", right, last.size());
  }

  @Override
  CompletableFuture<Optional<SenteQuestion>> find(StudyEngine.Job job) {
    return questions.sente(job);
  }

  @Override
  PlayedGame game(SenteQuestion question) {
    return question.game();
  }

  @Override
  GoPosition position(SenteQuestion question) {
    return question.position();
  }

  @Override
  void present(SenteQuestion question) {
    board.show(question.before());
    byte colour = question.game().colour(question.moves() - 1);
    board.playOut(List.of(question.last()), List.of(colour), 500, () -> {});
    ask.ask(StudyTexts.get("Study.senteGote.ask", question.lastName()), colour == GoPosition.BLACK);
  }

  @Override
  void controls(Stage stage) {
    choices.setVisible(stage == Stage.ASKING);
  }

  /**
   * @param sente the player says that the move has to be answered
   */
  void answer(boolean sente) {
    if (stage() != Stage.ASKING) return;
    SenteQuestion now = question();
    Tenuki.Verdict verdict = now.verdict();
    boolean isSente = verdict.answer() == Tenuki.Answer.NO;
    answered(
        sente ? "sente" : "gote",
        isSente ? "sente" : "gote",
        now.isRight(sente),
        0,
        StudyTexts.get(isSente ? "Study.senteGote.sente" : "Study.senteGote.gote"));
    String points = CountDrill.number(Math.abs(verdict.cost()));
    detail.setText(
        isSente
            ? StudyTexts.get("Study.tenuki.no.why", points, verdict.reply(), verdict.elsewhere())
            : StudyTexts.get("Study.tenuki.yes.why", verdict.elsewhere(), points));
    show(now);
  }

  /** The move asked about is 1, then what is bigger, or what follows when it is not answered. */
  private void show(SenteQuestion now) {
    board.show(now.position());
    int width = now.game().start().width();
    int height = now.game().start().height();
    boolean black = now.position().isBlackToMove();
    StudyBoard drawing = board.overlay();
    List<Integer> line = new ArrayList<>();
    for (String move : now.verdict().line()) line.add(StudyQuery.point(move, width, height));
    if (now.verdict().answer() == Tenuki.Answer.YES) line = line.subList(0, 1);
    line = new ArrayList<>(line);
    line.add(0, now.last());
    drawing.line(line, !black, 1, 0, BEAT);
    Region lost = now.verdict().lost();
    if (line.size() > 2 && !lost.isEmpty() && lost.sum() >= 1.5) {
      drawing.area(lost.points(), StudyUi.RED, 100 + BEAT * line.size());
    }
    board.draw();
  }

  @Override
  public boolean typed(KeyEvent event) {
    if (stage() == Stage.ASKING) {
      if (event.getKeyCode() == KeyEvent.VK_S || event.getKeyCode() == KeyEvent.VK_LEFT) {
        answer(true);
        return true;
      }
      if (event.getKeyCode() == KeyEvent.VK_G || event.getKeyCode() == KeyEvent.VK_RIGHT) {
        answer(false);
        return true;
      }
    }
    return super.typed(event);
  }
}
