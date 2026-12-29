package featurecat.lizzie.gui;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The files behind Quick save and the game kept at exit. They are in the {@code save} folder of the
 * work directory, wherever the program was started from: an installed app is started from a folder
 * it may not write to.
 */
public final class SaveSlots {
  private static final Logger LOG = LoggerFactory.getLogger(SaveSlots.class);
  private static final Pattern QUICK_SAVE = Pattern.compile("game\\d+\\.(sgf|bmp)");
  private static final String[] STATE = {"time", "move-number", "move-list"};

  private final File folder;

  public SaveSlots(File workDirectory) {
    folder = new File(workDirectory, "save");
    if (!folder.isDirectory()) folder.mkdirs();
  }

  /** A quick save, or with {@code auto} the game kept at exit (1) and while the app runs (2). */
  File file(boolean auto, int index, String extension) {
    return new File(folder, (auto ? "autoGame" : "game") + index + "." + extension);
  }

  /** The board of a saved game, or null when its picture is gone or cannot be read. */
  BufferedImage picture(boolean auto, int index) {
    File file = file(auto, index, "bmp");
    if (!file.isFile()) return null;
    try {
      return ImageIO.read(file);
    } catch (IOException | RuntimeException e) {
      LOG.info("the picture {} cannot be read", file, e);
      return null;
    }
  }

  /** Takes over the quick saves an older version left in the folder it was started from. */
  public void adopt(File startedFrom) {
    File old = new File(startedFrom, "save");
    File[] saves = old.listFiles((dir, name) -> QUICK_SAVE.matcher(name).matches());
    if (saves == null) return;
    for (File save : saves) {
      File mine = new File(folder, save.getName());
      if (mine.exists()) continue;
      try {
        move(save, mine);
      } catch (IOException e) {
        LOG.warn("could not take over the quick save {}", save, e);
      }
    }
  }

  /**
   * After a crash the game kept while the app ran is newer than the one kept at the last exit: it
   * takes that one's place, with its move and its moves.
   *
   * @return whether {@code state} changed
   */
  public boolean recover(JSONObject state) {
    if (state.optInt("save-auto-game-index2", -1) != -5) return false;
    File newer = file(true, 2, "sgf");
    if (newer.length() == 0) return false;
    try {
      move(newer, file(true, 1, "sgf"));
      File picture = file(true, 2, "bmp");
      if (picture.exists()) move(picture, file(true, 1, "bmp"));
    } catch (IOException e) {
      LOG.warn("could not take over the game kept before the crash", e);
      return false;
    }
    for (String key : STATE) {
      state.put("save-auto-game-" + key + 1, state.opt("save-auto-game-" + key + 2));
    }
    state.put("save-auto-game-index1", 1);
    state.put("save-auto-game-index2", -1);
    return true;
  }

  private static void move(File from, File to) throws IOException {
    Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
  }
}
