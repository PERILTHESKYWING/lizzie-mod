package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TitleTest {
  @TempDir Path folder;

  @Test
  void twentyTitlesEachFurtherThanTheLast() {
    assertEquals(20, Title.values().length);
    for (Title t : Title.values()) {
      if (t.next() == null) continue;
      assertTrue(t.next().points > t.points);
      assertEquals(t, Title.of(t.points));
      assertEquals(t, Title.of(t.next().points - 1));
    }
    assertNull(Title.AXE.next());
    assertEquals(0.5, Title.FROG.share(2_500), 1e-9);
    assertEquals(1, Title.AXE.share(99_000_000), 1e-9);
  }

  @Test
  void aListOfNamesHoweverItIsWritten() {
    assertEquals(
        List.of("Li Ming", "山下", "abc", "x_1"), Rivals.names("Li Ming\r\n山下、abc ,\n\n  x_1\tabc"));
    Rivals r = Rivals.open(folder);
    r.add(List.of("abc", "山下"));
    r.add(List.of("abc", "x"));
    r.remove(List.of("abc"));
    assertEquals(List.of("山下", "x"), Rivals.open(folder).names());
    // a name out of a kifu
    r.add(List.of("Lee, Sedol"));
    assertEquals(List.of("山下", "x", "Lee, Sedol"), Rivals.open(folder).names());
  }
}
