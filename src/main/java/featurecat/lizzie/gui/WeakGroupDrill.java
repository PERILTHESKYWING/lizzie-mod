package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Questions;
import featurecat.lizzie.practice.WeakGroup;
import featurecat.lizzie.study.StudyEngine;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * "Weakest group": a position of a real game; the player clicks the group most in danger. Then the
 * three weakest groups show how likely KataGo thinks each one lives.
 */
final class WeakGroupDrill extends QuestionDrill<WeakGroup> {
  static final String KIND = "weak";

  private final Questions questions;

  WeakGroupDrill(PracticeDesk desk, PracticeBoard board, Questions questions) {
    super(desk, board);
    this.questions = questions;
    build();
  }

  @Override
  String kind() {
    return KIND;
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.weak");
  }

  @Override
  public String sign() {
    return "XX./XO./XOX";
  }

  @Override
  public String reached() {
    return SenteDrill.right(desk.answers().of(KIND), StudyTexts.get("Study.weak.about"));
  }

  @Override
  CompletableFuture<Optional<WeakGroup>> find(StudyEngine.Job job) {
    return questions.weakGroup(job);
  }

  @Override
  PlayedGame game(WeakGroup question) {
    return question.game();
  }

  @Override
  GoPosition position(WeakGroup question) {
    return question.position();
  }

  @Override
  void present(WeakGroup question) {
    GoPosition position = question.position();
    board.show(position);
    ask.ask(
        StudyTexts.get(position.isBlackToMove() ? "Study.weak.askBlack" : "Study.weak.askWhite"),
        position.isBlackToMove());
  }

  @Override
  void controls(Stage stage) {}

  @Override
  public void clicked(int point) {
    if (stage() != Stage.ASKING) return;
    WeakGroup now = question();
    if (now.position().get(point) == GoPosition.EMPTY) return;
    WeakGroup.Group said =
        now.groups().stream().filter(g -> g.stones().contains(point)).findFirst().orElse(null);
    if (said == null) {
      detail.setText(StudyTexts.get("Study.weak.gone")); // dead already, or a stone or two
      return;
    }
    boolean ok = now.isRight(point);
    detail.setText("");
    answered(
        String.valueOf(percent(said)),
        String.valueOf(percent(now.weakest())),
        ok,
        said.safe() - now.weakest().safe(),
        StudyTexts.get(ok ? "Study.right" : "Study.weak.other"));
    detail.setText(StudyTexts.get("Study.weak.legend"));
    List<WeakGroup.Group> shown = new java.util.ArrayList<>(now.groups().subList(0, 3));
    if (!shown.contains(said)) shown.add(said);
    int width = now.game().start().width();
    StudyBoard drawing = board.overlay().clear();
    int at = 0;
    for (WeakGroup.Group group : shown) {
      if (group == now.weakest()) drawing.triangles(group.stones(), group.black(), at);
      drawing.tag(
          middle(group, width), percent(group) + "%", StudyUi.SURFACE, StudyUi.TEXT, at + 100);
      at += 260;
    }
    board.draw();
  }

  private static long percent(WeakGroup.Group group) {
    return Math.round(100 * group.safe());
  }

  /** The stone nearest to the middle of the group. */
  private static int middle(WeakGroup.Group group, int width) {
    double x = group.stones().stream().mapToInt(p -> p % width).average().orElse(0);
    double y = group.stones().stream().mapToInt(p -> p / width).average().orElse(0);
    return group.stones().stream()
        .min(java.util.Comparator.comparingDouble(p -> Math.hypot(p % width - x, p / width - y)))
        .orElseThrow();
  }
}
