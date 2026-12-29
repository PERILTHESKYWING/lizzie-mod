package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TurnsTest {
  @TempDir Path work;

  @Test
  void thePhoneHasOneWhoAnswersAtATime() throws Exception {
    Path folder = work.resolve(Turns.FOLDER);
    try (Turns lizzie = new Turns(folder);
        Turns helper = new Turns(folder)) {
      assertFalse(helper.isWindowOpen());
      assertTrue(helper.takePhone());
      assertTrue(helper.takePhone(), "it keeps what it has");
      assertTrue(lizzie.openWindow());
      assertTrue(helper.isWindowOpen());
      assertFalse(lizzie.takePhone());
      helper.leavePhone();
      assertTrue(lizzie.takePhone());
      assertFalse(helper.takePhone());
      lizzie.close();
      assertFalse(helper.isWindowOpen());
      assertTrue(helper.takePhone());
    }
  }

  @Test
  void thereIsOneHelperAndLizzieCanSendItAway() throws Exception {
    Path folder = work.resolve(Turns.FOLDER);
    try (Turns lizzie = new Turns(folder);
        Turns helper = new Turns(folder);
        Turns second = new Turns(folder)) {
      lizzie.endHelper();
      assertFalse(Files.exists(folder), "nobody uses it, so nothing is written");
      assertFalse(lizzie.isHelperThere());
      assertTrue(helper.beHelper());
      assertTrue(lizzie.isHelperThere());
      assertFalse(second.beHelper());
      assertFalse(helper.isHelperUnwanted());
      lizzie.endHelper();
      assertTrue(helper.isHelperUnwanted());
      helper.leaveHelper();
      assertTrue(second.beHelper());
      lizzie.welcomeHelper();
      assertFalse(second.isHelperUnwanted());
    }
  }

  /** What another process says, and that nobody waits for one that was killed. */
  @Test
  void aProcessThatIsKilledLetsGoOfEverything() throws Exception {
    Path folder = work.resolve(Turns.FOLDER);
    String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    Process other =
        new ProcessBuilder(
                java,
                "-Xshare:auto",
                "-cp",
                System.getProperty("java.class.path"),
                Holder.class.getName(),
                folder.toString())
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start();
    try (Turns here = new Turns(folder)) {
      assertEquals("true".length() * 3, other.getInputStream().readNBytes(12).length);
      assertTrue(here.isWindowOpen());
      assertTrue(here.isHelperThere());
      assertFalse(here.takePhone());
      assertTrue(here.openWindow(), "several windows may be open");
      other.destroyForcibly().waitFor(20, TimeUnit.SECONDS);
      // Windows gives the locks of a killed process back a moment after its end
      long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
      while (!here.takePhone() || !here.beHelper()) {
        assertTrue(System.nanoTime() < end, "the locks of a process that is gone stay");
        Thread.sleep(5);
      }
    } finally {
      other.destroyForcibly();
    }
  }

  static final class Holder {
    public static void main(String[] args) throws IOException, InterruptedException {
      Turns turns = new Turns(Path.of(args[0]));
      System.out.print("" + turns.openWindow() + turns.takePhone() + turns.beHelper());
      System.out.flush();
      Thread.sleep(60_000);
    }
  }
}
