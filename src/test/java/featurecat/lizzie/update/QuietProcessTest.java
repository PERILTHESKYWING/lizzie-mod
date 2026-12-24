package featurecat.lizzie.update;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class QuietProcessTest {
  /** Prints something and then hangs until it is stopped. */
  static final class Hangs {
    public static void main(String[] args) throws Exception {
      System.out.println("started");
      new java.util.concurrent.CountDownLatch(1).await();
    }
  }

  private static List<String> java(String... args) {
    List<String> command = new java.util.ArrayList<>();
    command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
    command.addAll(List.of(args));
    return command;
  }

  @Test
  void aProcessThatHangsIsGivenUpOnAfterTheTimeout() {
    assertTimeoutPreemptively(
        Duration.ofSeconds(20),
        () ->
            assertFalse(
                QuietProcess.succeeds(
                    java("-cp", System.getProperty("java.class.path"), Hangs.class.getName()),
                    300,
                    TimeUnit.MILLISECONDS)));
  }

  @Test
  void theExitCodeDecides() {
    assertTrue(QuietProcess.succeeds(java("-version"), 60, TimeUnit.SECONDS));
    assertFalse(QuietProcess.succeeds(java("-XX:+NoSuchOption"), 60, TimeUnit.SECONDS));
    assertFalse(QuietProcess.succeeds(List.of("no-such-program-here"), 1, TimeUnit.SECONDS));
  }
}
