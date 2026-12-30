package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.phone.Turns;
import java.io.File;
import java.io.IOException;
import java.net.DatagramSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

/** The helper as Windows starts it: by the launcher jpackage makes, with the window's options. */
@EnabledOnOs(OS.WINDOWS)
class PackagedPhoneHelperTest {
  private static final Duration PATIENCE = Duration.ofSeconds(40);

  @TempDir(cleanup = CleanupMode.ON_SUCCESS)
  Path folder;

  private Path log;

  private interface Question {
    boolean isTrue() throws IOException;
  }

  private void until(String what, Question question) throws Exception {
    long end = System.nanoTime() + PATIENCE.toNanos();
    while (!question.isTrue()) {
      assertTrue(System.nanoTime() < end, () -> what + ", but the helper says:\n" + said());
      Thread.sleep(50);
    }
  }

  private String said() {
    try {
      return Files.exists(log) ? Files.readString(log) : "nothing";
    } catch (IOException e) {
      return e.toString();
    }
  }

  private long times(String words) {
    return said().lines().filter(line -> line.contains(words)).count();
  }

  /** Lizzie's program around the classes of this build. */
  private Path program() throws Exception {
    Path input = Files.createDirectories(folder.resolve("input"));
    Path jar = input.resolve("lizzie-yzy2.5.3-shaded.jar");
    new JarOutputStream(Files.newOutputStream(jar)).close();
    String java = System.getProperty("java.home");
    Path said = folder.resolve("jpackage.log");
    Process jpackage =
        new ProcessBuilder(
                Path.of(java, "bin", "jpackage").toString(),
                "--type",
                "app-image",
                "--name",
                "Lizzie Next",
                "--input",
                input.toString(),
                "--main-jar",
                jar.getFileName().toString(),
                "--main-class",
                "featurecat.lizzie.Lizzie",
                "--add-modules",
                "java.base",
                "--dest",
                folder.toString())
            .redirectErrorStream(true)
            .redirectOutput(said.toFile())
            .start();
    assertTrue(jpackage.waitFor(2, TimeUnit.MINUTES));
    assertEquals(0, jpackage.exitValue(), () -> readQuietly(said));
    Path app = folder.resolve("Lizzie Next");
    List<String> config = new ArrayList<>(List.of("[Application]", "app.runtime=" + java));
    config.add("app.mainclass=featurecat.lizzie.Lizzie");
    for (String part : System.getProperty("java.class.path").split(File.pathSeparator)) {
      config.add("app.classpath=" + part);
    }
    config.addAll(
        List.of(
            "",
            "[JavaOptions]",
            "java-options=-XX:MaxRAMPercentage=50.0",
            "java-options=-XX:+UseZGC",
            "java-options=-XX:+ZGenerational"));
    Files.write(app.resolve("app").resolve("Lizzie Next.cfg"), config, StandardCharsets.UTF_8);
    return app.resolve("Lizzie Next.exe");
  }

  private static String readQuietly(Path file) {
    try {
      return Files.readString(file);
    } catch (IOException e) {
      return e.toString();
    }
  }

  private static Stream<ProcessHandle> running(Path program) {
    return ProcessHandle.allProcesses()
        .filter(process -> process.info().command().filter(program.toString()::equals).isPresent());
  }

  @Test
  void itAnswersThePhoneGivesWayToAWindowAndComesBack() throws Exception {
    Path program = program();
    Path work = Files.createDirectories(folder.resolve("user data"));
    Files.createDirectories(work.resolve("save"));
    int port;
    try (DatagramSocket free = new DatagramSocket()) {
      port = free.getLocalPort();
    }
    JSONObject ui =
        new JSONObject()
            .put(PhoneHome.ON, true)
            .put(PhoneHome.AWAY, false)
            .put(PhoneHome.PORT, port);
    Files.writeString(work.resolve("config.txt"), new JSONObject().put("ui", ui).toString());
    log = work.resolve(Turns.FOLDER).resolve("logs").resolve("app.log");
    try (Turns lizzie = new Turns(work.resolve(Turns.FOLDER))) {
      Process first =
          new ProcessBuilder(program.toString(), PhoneHelper.ARGUMENT, work.toString())
              .redirectErrorStream(true)
              .redirectOutput(folder.resolve("first.log").toFile())
              .start();
      until("it answers the phone", () -> times("the helper answers the phone") == 1);
      assertTrue(lizzie.isHelperThere());
      assertTrue(
          first.waitFor(PATIENCE.toSeconds(), TimeUnit.SECONDS), "the small one ended this one");
      assertFalse(lizzie.takePhone());

      until("a window opens", lizzie::openWindow);
      until("the window has the phone", lizzie::takePhone);
      until("the next helper waits", () -> times("The helper for the phone is there") == 2);
      assertEquals(1, times("the helper answers the phone"));

      lizzie.close();
      until("it answers again", () -> times("the helper answers the phone") == 2);
      lizzie.endHelper();
      until("it is gone", () -> running(program).findAny().isEmpty());
      assertEquals(0, times("ERROR"), this::said);
    } finally {
      running(program).forEach(ProcessHandle::destroyForcibly);
    }
  }
}
