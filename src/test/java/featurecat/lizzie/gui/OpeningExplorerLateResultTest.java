package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.SGFParser;
import featurecat.lizzie.rules.Zobrist;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An answer that arrives after the board changed is shown for the board as it is now. */
class OpeningExplorerLateResultTest {
  @TempDir Path tmp;
  private Config previousConfig;
  private int previousWidth;
  private int previousHeight;
  private BoardRenderer previousRenderer;

  @BeforeEach
  void setUp() {
    previousConfig = Lizzie.config;
    previousWidth = Board.boardWidth;
    previousHeight = Board.boardHeight;
    previousRenderer = LizzieFrame.boardRenderer;
    LizzieFrame.boardRenderer = null;
    Lizzie.config = ConfigTestHelper.createForTests(tmp.resolve("work"));
    Board.boardWidth = 19;
    Board.boardHeight = 19;
    Zobrist.init();
  }

  @AfterEach
  void tearDown() throws Exception {
    SwingUtilities.invokeAndWait(() -> {});
    Lizzie.config = previousConfig;
    Board.boardWidth = previousWidth;
    Board.boardHeight = previousHeight;
    LizzieFrame.boardRenderer = previousRenderer;
    Zobrist.init();
  }

  @Test
  void aLateResultIsShownInTheOrientationOfTheBoardNowDisplayed() throws Exception {
    Path dir = tmp.resolve("explorer");
    seed(dir);
    BoardHistoryList played = SGFParser.parseSgf("(;SZ[19];B[pd];W[dd])", false);
    played.next(); // after B[pd]
    // The same position rotated by 180 degrees: equal for the index, mirrored on the board.
    BoardHistoryList rotated = SGFParser.parseSgf("(;SZ[19];B[dp];W[pp])", false);
    while (rotated.next().isPresent()) {}
    AtomicReference<BoardHistoryList> shown = new AtomicReference<>(played);
    AtomicReference<OpeningExplorerPanel> panel = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () -> {
          panel.set(new OpeningExplorerPanel(dir, shown::get, () -> {}, () -> {}));
          panel.get().setOpen(true);
        });
    OpeningExplorerPanel p = panel.get();
    waitFor(() -> p.rowCount() == 1); // W[dd] after B[pd]
    SwingUtilities.invokeAndWait(
        () -> {
          // W[dd] is played and queried; before the answer arrives the user switches to the
          // rotated game, which the index treats as the same position.
          played.next();
          p.boardChanged();
          shown.set(rotated);
          p.boardChanged();
        });
    waitFor(() -> p.rowCount() == 2 && p.rowAt(0).detail().startsWith("2 "));
    SwingUtilities.invokeAndWait(
        () -> {
          // B[pp] of the stored games is D16 on the rotated board, not Q4.
          assertEquals(Board.convertCoordinatesToName(3, 3), p.rowAt(0).move());
          assertEquals(3, p.marks().marks().get(0).x());
          assertEquals(3, p.marks().marks().get(0).y());
        });
  }

  private void seed(Path dir) throws Exception {
    OpeningDatabase db = OpeningDatabase.open(dir);
    int id = db.createCollection("pros");
    List<Path> files = new ArrayList<>();
    String[] games = {
      "(;SZ[19]PB[a];B[pd];W[dd];B[pp])",
      "(;SZ[19]PB[b];B[pd];W[dd];B[pp])",
      "(;SZ[19]PB[c];B[pd];W[dd];B[dq])"
    };
    for (int i = 0; i < games.length; i++) {
      Path f = tmp.resolve("f" + i + ".sgf");
      Files.writeString(f, games[i], StandardCharsets.UTF_8);
      files.add(f);
    }
    OpeningImporter.importFiles(db, files, id, false, (a, b, c, d) -> {}, () -> false);
  }

  private static void waitFor(BooleanSupplier condition) throws Exception {
    long deadline = System.nanoTime() + 10_000_000_000L;
    AtomicReference<Boolean> ok = new AtomicReference<>(false);
    while (System.nanoTime() < deadline) {
      SwingUtilities.invokeAndWait(() -> ok.set(condition.getAsBoolean()));
      if (ok.get()) return;
      Thread.onSpinWait();
    }
    throw new AssertionError("condition not reached");
  }
}
