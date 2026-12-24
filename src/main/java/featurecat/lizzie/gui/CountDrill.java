package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Counting;
import featurecat.lizzie.practice.Questions;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyEngine;
import java.awt.Color;
import java.awt.event.KeyEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * "Count": the end of a real game. The player takes the dead stones off the board by hand and says
 * the score. Then a stone taken wrongly goes back to its place, the ones that were missed come off,
 * and the points of both sides show.
 */
final class CountDrill extends QuestionDrill<Counting> {
  static final String KIND = "count";
  private static final int RECENT = 20;
  private static final Color BLACKS = new Color(0x10, 0x10, 0x12);
  private static final Color WHITES = new Color(0xFF, 0xFD, 0xF6);

  private final Questions questions;
  private final PracticeScore score = new PracticeScore();
  private final StudyButton done;
  private final Set<Integer> lifted = new HashSet<>();

  CountDrill(PracticeDesk desk, PracticeBoard board, Questions questions) {
    super(desk, board);
    this.questions = questions;
    done = StudyButton.main(StudyTexts.get("Study.done"), this::done);
    build(score, done);
  }

  @Override
  String kind() {
    return KIND;
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.count");
  }

  @Override
  public String sign() {
    return "OO./Ox./OO.";
  }

  @Override
  public String reached() {
    List<AnswerLog.Answer> all = desk.answers().of(KIND);
    if (all.isEmpty()) return StudyTexts.get("Study.count.about");
    double[] offs =
        all.subList(Math.max(0, all.size() - RECENT), all.size()).stream()
            .mapToDouble(AnswerLog.Answer::off)
            .sorted()
            .toArray();
    long usual = Math.round(offs[offs.length / 2]);
    return usual == 0
        ? StudyTexts.get("Study.count.exact")
        : StudyTexts.get("Study.count.reached", usual);
  }

  @Override
  CompletableFuture<Optional<Counting>> find(StudyEngine.Job job) {
    return questions.counting(job);
  }

  @Override
  PlayedGame game(Counting question) {
    return question.game();
  }

  @Override
  GoPosition position(Counting question) {
    return question.end();
  }

  @Override
  void present(Counting question) {
    lifted.clear();
    board.show(question.end());
    score.start(question.komi());
    ask.ask(StudyTexts.get("Study.count.ask"), null);
    detail.setText(StudyTexts.get("Study.count.komi", number(question.komi())));
  }

  @Override
  void controls(Stage stage) {
    score.setVisible(stage == Stage.ASKING);
    done.setVisible(stage == Stage.ASKING);
  }

  @Override
  public void clicked(int point) {
    if (stage() != Stage.ASKING) return;
    GoPosition end = question().end();
    if (end.get(point) == GoPosition.EMPTY) return;
    Set<Integer> group = question().together(point);
    boolean black = end.get(point) == GoPosition.BLACK;
    StudyBoard drawing = board.overlay().clear();
    if (lifted.contains(point)) {
      lifted.removeAll(group);
    } else {
      lifted.addAll(group);
      for (int stone : group) drawing.lift(stone, black, 0);
    }
    board.hide(lifted);
    if (!drawing.isEmpty()) board.draw(() -> board.overlay().clear());
  }

  void done() {
    if (stage() != Stage.ASKING) return;
    Counting now = question();
    double said = score.score();
    double off = Math.abs(said - now.score());
    Set<Integer> wrong = now.wronglyLifted(lifted);
    Set<Integer> missed = now.missed(lifted);
    boolean ok = off <= 1 && wrong.isEmpty();
    String truth = result(now.score());
    answered(
        number(said),
        number(now.score()),
        ok,
        off,
        off <= 1 && !wrong.isEmpty()
            ? truth // the figure is fine, the stones below are not
            : off < 0.6
                ? StudyTexts.get("Study.count.right", truth)
                : StudyTexts.get("Study.count.off", truth, number(off)));
    if (!wrong.isEmpty()) detail.setText(StudyTexts.get("Study.count.alive"));
    else if (!missed.isEmpty()) detail.setText(StudyTexts.get("Study.count.dead"));
    else detail.setText("");
    reveal(now, wrong, missed);
  }

  /** Stones go back, dead ones come off, then the points of both sides. */
  private void reveal(Counting now, Set<Integer> wrong, Set<Integer> missed) {
    GoPosition end = now.end();
    Set<Integer> off = new HashSet<>(lifted);
    off.addAll(missed);
    off.addAll(now.dead());
    Set<Integer> hidden = new HashSet<>(off);
    off.removeAll(wrong);
    board.hide(hidden);
    StudyBoard drawing = board.overlay().clear();
    for (int stone : missed) drawing.lift(stone, end.get(stone) == GoPosition.BLACK, 0);
    int at = missed.isEmpty() ? 0 : 340;
    for (int stone : wrong) drawing.stone(stone, end.get(stone) == GoPosition.BLACK, "", at);
    if (!wrong.isEmpty()) {
      drawing.triangles(ofColour(end, wrong, GoPosition.BLACK), true, at + 200);
      drawing.triangles(ofColour(end, wrong, GoPosition.WHITE), false, at + 200);
      at += 500;
    }
    drawing.squares(empty(end, now.black(), off), BLACKS, at + 100);
    drawing.squares(empty(end, now.white(), off), WHITES, at + 100);
    board.draw();
  }

  private static Set<Integer> ofColour(GoPosition position, Set<Integer> points, byte colour) {
    Set<Integer> some = new HashSet<>(points);
    some.removeIf(p -> position.get(p) != colour);
    return some;
  }

  /** The points of a side with no stone on them once the dead ones are off. */
  private static Set<Integer> empty(GoPosition end, Set<Integer> points, Set<Integer> off) {
    Set<Integer> some = new HashSet<>(points);
    some.removeIf(p -> end.get(p) != GoPosition.EMPTY && !off.contains(p));
    return some;
  }

  private static String result(double score) {
    if (Math.abs(score) < 0.25) return StudyTexts.get("Study.count.draw");
    return StudyTexts.get(
        score > 0 ? "Study.count.black" : "Study.count.white", number(Math.abs(score)));
  }

  /** A number with its half point only when it has one. */
  static String number(double value) {
    double rounded = Math.round(value * 2) / 2.0;
    return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
  }

  @Override
  public boolean typed(KeyEvent event) {
    if (stage() == Stage.ASKING) {
      if (event.getKeyCode() == KeyEvent.VK_ENTER) {
        done();
        return true;
      }
      if (score.typed(event)) return true;
    }
    return super.typed(event);
  }

  // For tests

  PracticeScore score() {
    return score;
  }

  Set<Integer> lifted() {
    return lifted;
  }
}
