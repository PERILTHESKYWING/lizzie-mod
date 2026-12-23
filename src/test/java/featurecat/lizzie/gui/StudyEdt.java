package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.SwingUtilities;

/** Runs the steps of a study test on the event thread. */
final class StudyEdt {
  interface Step {
    void run() throws Exception;
  }

  private StudyEdt() {}

  static <T> T get(Callable<T> task) throws Exception {
    FutureTask<T> run = new FutureTask<>(task);
    SwingUtilities.invokeLater(run);
    return run.get();
  }

  static void run(Step step) throws Exception {
    get(
        () -> {
          step.run();
          return null;
        });
  }

  /** Waits until {@code done}, asked on the event thread, is true. */
  static void until(Callable<Boolean> done) throws Exception {
    long end = System.nanoTime() + 10_000_000_000L;
    while (!get(done)) {
      assertTrue(System.nanoTime() < end, "nothing happened");
      Thread.sleep(5);
    }
  }
}
