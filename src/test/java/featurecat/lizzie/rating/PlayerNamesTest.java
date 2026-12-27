package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.Charset;
import java.nio.file.Files;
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

  @Test
  void aListSavedByNotepadIsReadAndNotWrittenOver() throws Exception {
    Path file = folder.resolve(PlayerNames.FILE);
    String list = "# 我的名单\r\n柯洁 = 潜伏, 柯潔九段\r\n芈昱廷 = 小米, 密密麻麻\r\n";
    Files.write(file, list.getBytes(Charset.forName("GBK")));
    assertEquals(directory().id("柯洁"), directory().id("潜伏"));
    PlayerNames.join(folder, List.of("Lee", "Lee2"));
    assertTrue(PlayerNames.read(folder).startsWith(list), PlayerNames.read(folder));

    Files.writeString(file, "\uFEFFLee = Lee2\n");
    assertEquals(directory().id("Lee"), directory().id("Lee2"));
  }

  @Test
  void aNameWithACommaIsOneName() throws Exception {
    PlayerNames.join(folder, List.of("me", "Lee, Sedol", "#1"));
    PlayerNames.join(folder, List.of("Park, Junghwan", "Park"));
    PlayerDirectory d = directory();
    assertEquals(d.id("me"), d.id("Lee, Sedol"));
    assertEquals(d.id("me"), d.id("#1"));
    assertNotEquals(d.id("me"), d.id("Lee"));
    assertEquals(d.id("Park"), d.id("Park, Junghwan"));
    assertEquals("Park, Junghwan", d.preferredName(d.id("Park")));
    PlayerNames.leave(folder, "#1");
    assertEquals(directory().id("me"), directory().id("Lee, Sedol"));
    PlayerNames.leave(folder, "Lee, Sedol");
    assertNotEquals(directory().id("me"), directory().id("Lee, Sedol"));
    // quotes within a name are its own
    PlayerDirectory old = PlayerDirectory.of(List.of("Bob \"B\" Ross = bob\"1\", b2"), List.of());
    assertEquals(old.id("b2"), old.id("bob\"1\""));
    assertEquals("Bob \"B\" Ross", old.preferredName(old.id("b2")));
  }

  @Test
  void aNameIsTakenBackAndTheRestStaysAsItWasWritten() throws Exception {
    PlayerNames.write(folder, "# my list\n柯洁 = 柯潔,kejie\nLee = Lee2, Lee3\n");
    PlayerNames.join(folder, List.of("Lee", "Stranger"));
    assertTrue(PlayerNames.joins(PlayerNames.read(folder), "stranger"));
    PlayerNames.leave(folder, "stranger");
    assertEquals("# my list\n柯洁 = 柯潔,kejie\nLee = Lee2, Lee3\n", PlayerNames.read(folder));
    PlayerNames.leave(folder, "Lee2");
    PlayerNames.leave(folder, "nobody");
    assertEquals("# my list\n柯洁 = 柯潔,kejie\nLee = Lee3\n", PlayerNames.read(folder));
    assertFalse(PlayerNames.joins(PlayerNames.read(folder), "Lee2"));
  }
}
