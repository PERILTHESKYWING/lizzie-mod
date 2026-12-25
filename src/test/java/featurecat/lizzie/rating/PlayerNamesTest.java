package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerNamesTest {
  @TempDir Path folder;

  private PlayerDirectory directory() {
    return PlayerDirectory.of(List.of(PlayerNames.read(folder)), List.of());
  }

  @Test
  void theListIsKeptAsItIsWritten() throws Exception {
    assertEquals("", PlayerNames.read(folder));
    PlayerNames.write(folder, "柯洁 = 柯潔, kejie\nLee = Lee2\n");
    assertTrue(PlayerNames.read(folder).startsWith("柯洁 = 柯潔, kejie\nLee = Lee2"));
    assertEquals(directory().id("柯洁"), directory().id("kejie"));
  }

  @Test
  void joiningAddsToWhatIsThere() throws Exception {
    PlayerNames.write(folder, "柯洁 = 柯潔");
    PlayerNames.join(folder, List.of("Lee", "Lee2"));
    PlayerNames.join(folder, List.of("柯洁", "kejie"));
    PlayerDirectory d = directory();
    assertEquals(d.id("柯潔"), d.id("kejie"));
    assertEquals(d.id("Lee"), d.id("Lee2"));
    assertNotEquals(d.id("Lee"), d.id("kejie"));
  }
}
