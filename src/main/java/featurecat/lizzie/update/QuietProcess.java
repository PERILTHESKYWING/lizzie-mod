package featurecat.lizzie.update;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** A short command whose output nobody reads. */
final class QuietProcess {
  private QuietProcess() {}

  /** Whether the command ends with exit code 0 in time; it is stopped when it does not. */
  static boolean succeeds(List<String> command, long timeout, TimeUnit unit) {
    try {
      // The output is discarded, not read: reading it here would wait for the process to end and
      // the timeout would never apply.
      Process process =
          new ProcessBuilder(command)
              .redirectErrorStream(true)
              .redirectOutput(ProcessBuilder.Redirect.DISCARD)
              .start();
      process.getOutputStream().close();
      try {
        return process.waitFor(timeout, unit) && process.exitValue() == 0;
      } finally {
        process.destroyForcibly();
      }
    } catch (IOException e) {
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }
}
