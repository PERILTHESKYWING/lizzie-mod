package featurecat.lizzie.gui;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.SGFParser;
import featurecat.lizzie.util.Utils;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Predicate;
import org.slf4j.LoggerFactory;

/** The files of a batch analysis: which one comes next, and saving what was found in it. */
final class BatchKifus {
  private BatchKifus() {}

  /**
   * Opens the first file from {@code index} on that can be opened. A broken file must neither end
   * the batch nor leave the previous game on the board to be analysed and saved under its name.
   *
   * @return the place of the file that was opened, or -1 when none is left
   */
  static int open(List<File> files, int index, Predicate<File> load) {
    for (int i = index; i < files.size(); i++) {
      if (load.test(files.get(i))) return i;
    }
    return -1;
  }

  /** Saves the analysed game next to the file it came from, and says so when that fails. */
  static void save(Board board, File kifu, File workDirectory, ResourceBundle texts) {
    try {
      Path output =
          BottomToolbar.resolveAutoAnalyzeOutput(
              kifu,
              workDirectory,
              texts.getString("Leelaz.analyzed"),
              LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")));
      SGFParser.save(board, output.toString());
    } catch (IOException | RuntimeException failure) {
      LoggerFactory.getLogger(BatchKifus.class).warn("Could not save an analysed game", failure);
      Utils.showMsgNoModal(texts.getString("LizzieFrame.saveFileFailed") + " " + kifu.getName());
    }
  }
}
