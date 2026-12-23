package featurecat.lizzie.gui;

import featurecat.lizzie.study.GameStudy;
import featurecat.lizzie.study.StudyEngine;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.SwingUtilities;

/**
 * The questions a study view has asked and not dropped. Answers come on the event thread, and only
 * while their question still matters.
 */
final class StudyAsk {
  private final Consumer<Throwable> failed;
  private StudyEngine.Job job = new StudyEngine.Job();

  /**
   * @param failed hears why the engine could not answer; the other questions are dropped then
   */
  StudyAsk(Consumer<Throwable> failed) {
    this.failed = failed;
  }

  /** Forgets every question asked so far. */
  void drop() {
    job.cancel();
    job = new StudyEngine.Job();
  }

  <T> void ask(Function<StudyEngine.Job, CompletableFuture<T>> question, Consumer<T> answered) {
    StudyEngine.Job asked = job;
    question
        .apply(asked)
        .whenComplete(
            (answer, failure) ->
                SwingUtilities.invokeLater(
                    () -> {
                      if (asked != job) return;
                      if (failure == null) answered.accept(answer);
                      else if (!GameStudy.isCancelled(failure)) {
                        drop();
                        failed.accept(failure);
                      }
                    }));
  }
}
