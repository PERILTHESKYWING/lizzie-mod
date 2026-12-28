package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class LibraryLevelsTest {
  @Test
  void datesOfRecords() {
    assertEquals(LocalDate.of(2025, 3, 4), LibraryLevels.day("2025-03-04"));
    assertEquals(LocalDate.of(2025, 3, 4), LibraryLevels.day("2025/3/4 20:15"));
    assertNull(LibraryLevels.day("2025-03"));
    assertNull(LibraryLevels.day("2025-13-40"));
    assertNull(LibraryLevels.day(""));
  }

  @Test
  void aDayStillToComeIsATypingMistakeAndNotTheNewestGame() {
    assertNull(LibraryLevels.day(LocalDate.now().plusYears(9).toString()));
    LocalDate tomorrow = LocalDate.now().plusDays(1); // it is that day already in the east
    assertEquals(tomorrow, LibraryLevels.day(tomorrow.toString()));
  }
}
