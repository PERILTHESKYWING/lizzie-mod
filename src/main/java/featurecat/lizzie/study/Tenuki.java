package featurecat.lizzie.study;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Whether the opponent's last move can be left unanswered, and what happens then. */
public final class Tenuki {
  /** Differences below this many points decide nothing. */
  static final double CLOSE = 1.0;

  private static final int NEAR = 4;
  private static final int LINE = 7;
  private static final double CHANGE = 0.25;

  public enum Answer {
    YES,
    EITHER,
    NO
  }

  /**
   * @param cost the points playing elsewhere costs against the best answer; negative when it gains
   * @param reply the best answer near the last move
   * @param elsewhere the best move anywhere else
   * @param line the opponent's best continuation there after {@code elsewhere}, that move first
   * @param lost the area that is lost then
   */
  public record Verdict(
      Answer answer, double cost, String reply, String elsewhere, List<String> line, Region lost) {}

  private final StudyEngine engine;
  private final int visits;

  public Tenuki(StudyEngine engine) {
    this(engine, 200);
  }

  /**
   * @param visits how long each of the two choices is looked at
   */
  public Tenuki(StudyEngine engine, int visits) {
    this.engine = engine;
    this.visits = visits;
  }

  /** Compares answering {@code last}, the move just played, with the best move elsewhere. */
  public CompletableFuture<Verdict> judge(StudyQuery position, String last, StudyEngine.Job job) {
    int width = position.width();
    int height = position.height();
    int point = StudyQuery.point(last, width, height);
    return engine
        .ask(position.visits(1).policy(), job)
        .thenCompose(
            root -> {
              List<String> local = new ArrayList<>();
              List<String> others = new ArrayList<>();
              for (int i = 0; i < width * height; i++) {
                if (root.policy()[i] < 0) continue; // not a legal move
                boolean near = Region.isNear(i, point, width, NEAR);
                (near ? local : others).add(StudyQuery.name(i, width, height));
              }
              if (local.isEmpty() || others.isEmpty()) {
                return CompletableFuture.completedFuture((Verdict) null);
              }
              return compare(position, local, others, job);
            });
  }

  private CompletableFuture<Verdict> compare(
      StudyQuery position, List<String> local, List<String> others, StudyEngine.Job job) {
    CompletableFuture<StudyAnswer> here =
        engine.ask(position.only(local).visits(visits).ownership(), job);
    CompletableFuture<StudyAnswer> there = engine.ask(position.only(others).visits(visits), job);
    return here.thenCombine(there, (a, b) -> new StudyAnswer[] {a, b})
        .thenCompose(
            answers -> {
              StudyAnswer.Move reply = answers[0].best().orElse(null);
              StudyAnswer.Move elsewhere = answers[1].best().orElse(null);
              if (reply == null || elsewhere == null) {
                return CompletableFuture.completedFuture((Verdict) null);
              }
              double cost = reply.lead() - elsewhere.lead();
              return engine
                  .ask(
                      position.play(elsewhere.move()).only(local).visits(visits / 2).ownership(),
                      job)
                  .thenApply(
                      punished -> verdict(position, answers[0], cost, reply, elsewhere, punished));
            });
  }

  static Verdict verdict(
      StudyQuery position,
      StudyAnswer answered,
      double cost,
      StudyAnswer.Move reply,
      StudyAnswer.Move elsewhere,
      StudyAnswer punished) {
    int width = position.width();
    int height = position.height();
    List<String> line = new ArrayList<>(List.of(elsewhere.move()));
    Region lost = new Region(List.of(), 0);
    StudyAnswer.Move punisher = punished.best().orElse(null);
    if (punisher != null) {
      // The line stays with the fight: it ends where both sides turn away from it.
      int from = StudyQuery.point(punisher.move(), width, height);
      for (String move : punisher.line()) {
        int at = StudyQuery.point(move, width, height);
        if (line.size() >= LINE || at < 0 || !Region.isNear(at, from, width, NEAR + 2)) break;
        line.add(move);
      }
      double[] change = new double[width * height];
      for (int i = 0; i < change.length; i++) {
        change[i] = answered.ownership()[i] + punished.ownership()[i];
      }
      lost = Region.around(change, width, from, CHANGE);
    }
    Answer answer = cost >= CLOSE ? Answer.NO : cost <= -CLOSE ? Answer.YES : Answer.EITHER;
    return new Verdict(answer, cost, reply.move(), elsewhere.move(), List.copyOf(line), lost);
  }
}
