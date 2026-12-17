package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerStrengthChoicesTest {
  @TempDir Path dir;

  private int visits(PlayerStrengthChoices c) {
    return PlayerStrengthChoices.DEPTHS[c.depth()];
  }

  @Test
  void aDepthChosenBeforeQuickWasAddedKeepsItsVisits() throws IOException {
    // The old list was Fast 64, Normal 200, Precise 500, saved by place.
    for (int old = 0; old < 3; old++) {
      Files.writeString(
          dir.resolve(PlayerStrengthChoices.FILE),
          "{\"collections\":[2],\"depth\":" + old + ",\"sort\":1}",
          StandardCharsets.UTF_8);
      assertEquals(new int[] {64, 200, 500}[old], visits(PlayerStrengthChoices.load(dir)));
    }
  }

  @Test
  void theChosenDepthIsSavedByItsVisits() {
    assertEquals(200, visits(PlayerStrengthChoices.load(dir)));
    PlayerStrengthChoices quick = new PlayerStrengthChoices(Set.of(3), 0, 2);
    quick.save(dir);
    assertEquals(quick, PlayerStrengthChoices.load(dir));
    assertEquals(16, visits(PlayerStrengthChoices.load(dir)));
  }
}
