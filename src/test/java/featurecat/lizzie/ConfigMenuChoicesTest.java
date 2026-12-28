package featurecat.lizzie;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigMenuChoicesTest {
  @TempDir Path workDir;

  @Test
  void ownNumbersOfMovesToAllowAndToAvoidComeBackEachAsItWas() throws Exception {
    Files.createDirectory(workDir.resolve("save"));
    Files.writeString(
        workDir.resolve("config.txt"),
        "{\"ui\":{\"select-allow-custom-moves\":12,\"select-avoid-custom-moves\":30}}",
        StandardCharsets.UTF_8);

    Config config = ConfigTestHelper.createBootstrapped(workDir);

    assertEquals(12, config.selectAllowCustomMoves);
    assertEquals(30, config.selectAvoidCustomMoves);
  }
}
