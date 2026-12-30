package featurecat.lizzie.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class BackgroundLizzieTest {
  @TempDir Path folder;

  @Test
  void outsideThePackagedAppThereIsNone() {
    assertNull(BackgroundLizzie.of("--helper", folder));
  }

  @Test
  void windowsIsToldTheProgramAndTheFolderInQuotes() {
    BackgroundLizzie lizzie =
        new BackgroundLizzie(
            List.of("C:\\Go (1)\\Lizzie Next.exe"), "--helper", Path.of("user data"));
    assertEquals("\"C:\\Go (1)\\Lizzie Next.exe\" --helper \"user data\"", lizzie.command());
  }

  @Test
  void theSmallJavaComesInThroughTheEnvironmentAndOnce() {
    Map<String, String> environment = new HashMap<>();
    environment.put("_JAVA_OPTIONS", "-Dmine=1");
    BackgroundLizzie.small(environment);
    String options = environment.get("_JAVA_OPTIONS");
    assertEquals("-Dmine=1 " + BackgroundLizzie.OPTIONS, options);
    BackgroundLizzie.small(environment);
    assertEquals(options, environment.get("_JAVA_OPTIONS"), "the next one has it from this one");
  }

  @Test
  @DisabledOnOs(OS.WINDOWS)
  void itIsStartedWithTheFolderAndWhatComesAfterIt() throws Exception {
    Path program = folder.resolve("Lizzie Next");
    Path said = folder.resolve("said");
    Files.writeString(
        program,
        "#!/bin/sh\nprintf '%s|' \"$@\" \"$(pwd)\" \"$LIZZIE_BACKGROUND\" > '" + said + "'\n");
    assertTrue(program.toFile().setExecutable(true));
    Path work = folder.resolve("user data");
    Process process =
        new BackgroundLizzie(List.of(program.toString()), "--helper", work).start("42");
    assertTrue(process.waitFor(20, TimeUnit.SECONDS));
    assertEquals("--helper|" + work + "|42|" + folder.toRealPath() + "|1|", Files.readString(said));
  }
}
