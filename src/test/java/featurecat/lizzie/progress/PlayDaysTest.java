package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayDaysTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  @Test
  void keepsEachDayOnce(@TempDir Path dir) throws IOException {
    PlayDays days = PlayDays.open(dir.resolve("progress"));
    days.add(TODAY);
    days.add(TODAY);
    PlayDays.open(dir.resolve("progress")).add(TODAY.plusDays(1));

    assertEquals(Set.of(TODAY, TODAY.plusDays(1)), PlayDays.open(dir.resolve("progress")).days());
    assertEquals(2, Files.readAllLines(dir.resolve("progress").resolve(PlayDays.FILE)).size());
  }

  @Test
  void aDayAddedAfterACutOffLineIsKept(@TempDir Path dir) throws IOException {
    // the app was closed in the middle of writing a day
    Files.writeString(dir.resolve(PlayDays.FILE), "2026-12-21\n2026-12-");

    PlayDays.open(dir).add(TODAY);

    assertEquals(Set.of(LocalDate.of(2026, 12, 21), TODAY), PlayDays.open(dir).days());
  }
}
