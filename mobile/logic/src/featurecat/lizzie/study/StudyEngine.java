package featurecat.lizzie.study;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import org.json.JSONObject;

/**
 * The phone's stand-in for the desktop's engine of the study tools, with the same questions and
 * answers: the page sends them to the computer or to its own networks.
 */
public final class StudyEngine implements AutoCloseable {
  /** Who answers a question; both sides in the JSON of KataGo's analysis engine. */
  @FunctionalInterface
  public interface Asker {
    void ask(JSONObject query, Job job, CompletableFuture<JSONObject> answer);
  }

  /** The questions of one feature, dropped together when it closes or moves on. */
  public static class Job {
    private boolean cancelled;

    public void cancel() {
      cancelled = true;
    }

    public boolean isCancelled() {
      return cancelled;
    }
  }

  private final Asker asker;

  public StudyEngine(Asker asker) {
    this.asker = asker;
  }

  /** See the desktop's {@code StudyEngine.compare}. */
  public CompletableFuture<StudyAnswer> compare(StudyQuery position, int visits, Job job) {
    return ask(position.visits(visits), job)
        .thenCompose(
            answer -> {
              boolean compared = answer.moves().stream().skip(1).anyMatch(m -> m.visits() > 1);
              if (compared || answer.moves().isEmpty()) {
                return CompletableFuture.completedFuture(answer);
              }
              String best = answer.moves().get(0).move();
              return ask(position.without(best).visits(Math.max(10, visits / 4)), job)
                  .thenApply(answer::and);
            });
  }

  public CompletableFuture<StudyAnswer> ask(StudyQuery query, Job job) {
    CompletableFuture<JSONObject> answer = new CompletableFuture<>();
    if (job.isCancelled()) answer.completeExceptionally(new CancellationException());
    else asker.ask(query.json(), job, answer);
    return answer.thenApply(
        reply -> {
          if (job.isCancelled()) throw new CancellationException();
          return StudyAnswer.parse(reply);
        });
  }

  @Override
  public void close() {}
}
