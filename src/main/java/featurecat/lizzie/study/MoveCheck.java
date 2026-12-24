package featurecat.lizzie.study;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * How good a move is that a player chose.
 *
 * @param lost the points it costs against the best move; never below 0
 * @param line what KataGo expects from it on, the move first: how it is punished
 * @param best the best move
 */
public record MoveCheck(double lost, List<String> line, String best) {
  public static CompletableFuture<MoveCheck> of(
      StudyEngine engine, StudyQuery position, String move, int visits, StudyEngine.Job job) {
    return engine
        .ask(position.visits(visits), job)
        .thenCombine(
            engine.ask(position.only(move).visits(visits), job),
            (free, own) ->
                new MoveCheck(
                    Math.max(0, free.bestLead() - own.bestLead()),
                    own.best().map(StudyAnswer.Move::line).orElse(List.of(move)),
                    free.best().map(StudyAnswer.Move::move).orElse(move)));
  }
}
