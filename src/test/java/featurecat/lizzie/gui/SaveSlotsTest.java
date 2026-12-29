package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SaveSlotsTest {
  @TempDir Path work;

  @Test
  void quickSavesAndTheGameKeptAtExitAreInTheWorkFolder() {
    SaveSlots slots = new SaveSlots(work.toFile());

    assertEquals(work.resolve("save/game3.sgf").toFile(), slots.file(false, 3, "sgf"));
    assertEquals(work.resolve("save/autoGame1.bmp").toFile(), slots.file(true, 1, "bmp"));
    assertTrue(Files.isDirectory(work.resolve("save")));
  }

  @Test
  void afterACrashTheNewerGameIsTheOneToGoOnWithTogetherWithItsMoves() throws IOException {
    SaveSlots slots = new SaveSlots(work.toFile());
    write(slots.file(true, 1, "sgf"), "(;B[aa])");
    write(slots.file(true, 1, "bmp"), "old picture");
    write(slots.file(true, 2, "sgf"), "(;B[bb])");
    write(slots.file(true, 2, "bmp"), "new picture");
    JSONObject state = state(1, -5);

    assertTrue(slots.recover(state));

    assertEquals("(;B[bb])", read(slots.file(true, 1, "sgf")));
    assertEquals("new picture", read(slots.file(true, 1, "bmp")));
    assertEquals("later", state.getString("save-auto-game-time1"));
    assertEquals(9, state.getInt("save-auto-game-move-number1"));
    assertEquals("1,1,b", state.getString("save-auto-game-move-list1"));
    assertFalse(slots.recover(state), "once is enough");
  }

  @Test
  void aGameKeptAtExitStaysWhenThereWasNoCrashOrNothingToRecover() throws IOException {
    SaveSlots slots = new SaveSlots(work.toFile());
    write(slots.file(true, 1, "sgf"), "(;B[aa])");
    write(slots.file(true, 2, "sgf"), "(;B[bb])");
    assertFalse(slots.recover(state(1, -1)));
    write(slots.file(true, 2, "sgf"), "");
    assertFalse(slots.recover(state(1, -5)));

    assertEquals("(;B[aa])", read(slots.file(true, 1, "sgf")));
  }

  @Test
  void aGameWhosePictureIsGoneOrBrokenIsStillListed() throws IOException {
    SaveSlots slots = new SaveSlots(work.toFile());
    assertNull(slots.picture(false, 1));
    write(slots.file(false, 1, "bmp"), "");
    assertNull(slots.picture(false, 1));
    write(slots.file(false, 1, "bmp"), "BM and then nothing that makes sense");
    assertNull(slots.picture(false, 1));

    ImageIO.write(
        new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "bmp", slots.file(false, 1, "bmp"));
    assertEquals(8, slots.picture(false, 1).getWidth());
  }

  @Test
  void quickSavesOfAnOlderVersionAreTakenOver(@TempDir Path startedFrom) throws IOException {
    Files.createDirectories(startedFrom.resolve("save"));
    write(startedFrom.resolve("save/game1.sgf").toFile(), "old 1");
    write(startedFrom.resolve("save/game2.sgf").toFile(), "old 2");
    write(startedFrom.resolve("save/autoGame1.sgf").toFile(), "old exit");
    SaveSlots slots = new SaveSlots(work.toFile());
    write(slots.file(false, 1, "sgf"), "new 1");

    slots.adopt(startedFrom.toFile());
    slots.adopt(work.toFile());

    assertEquals("new 1", read(slots.file(false, 1, "sgf")));
    assertEquals("old 2", read(slots.file(false, 2, "sgf")));
    assertFalse(slots.file(true, 1, "sgf").exists());
  }

  private static JSONObject state(int first, int second) {
    JSONObject state = new JSONObject();
    state.put("save-auto-game-index1", first);
    state.put("save-auto-game-time1", "earlier");
    state.put("save-auto-game-move-number1", 5);
    state.put("save-auto-game-move-list1", "0,0,b");
    state.put("save-auto-game-index2", second);
    state.put("save-auto-game-time2", "later");
    state.put("save-auto-game-move-number2", 9);
    state.put("save-auto-game-move-list2", "1,1,b");
    return state;
  }

  private static void write(File file, String text) throws IOException {
    Files.writeString(file.toPath(), text);
  }

  private static String read(File file) throws IOException {
    return Files.readString(file.toPath());
  }
}
