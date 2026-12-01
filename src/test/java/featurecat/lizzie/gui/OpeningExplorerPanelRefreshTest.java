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
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The main window calls {@link OpeningExplorerPanel#boardChanged()} on every refresh: refreshes of
 * an unchanged position must not rebuild the panel, and a query still running must not show the
 * previous position's statistics mapped onto the new board.
 */
class OpeningExplorerPanelRefreshTest {
  @TempDir Path tmp;
  private Config previousConfig;
  private int previousWidth;
  private int previousHeight;
  private BoardRenderer previousRenderer;
  private int fileNo;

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

  private void seed(Path dir) throws Exception {
    OpeningDatabase db = OpeningDatabase.open(dir);
    int id = db.createCollection("pros");
    List<Path> files =
        List.of(
            write("(;SZ[19]PB[a];B[pd];W[dd];B[pp])"),
            write("(;SZ[19]PB[b];B[pd];W[dd];B[pp])"),
            write("(;SZ[19]PB[c];B[pd];W[dd];B[dq])"));
    OpeningImporter.importFiles(db, files, id, false, (a, b, c, d) -> {}, () -> false);
  }

  private Path write(String sgf) throws Exception {
    Path p = tmp.resolve("f" + (fileNo++) + ".sgf");
    Files.writeString(p, sgf, StandardCharsets.UTF_8);
    return p;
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

  @Test
  void repeatedRefreshesOfTheSamePositionDoNotRebuildTheList() throws Exception {
    Path dir = tmp.resolve("explorer-refresh");
    seed(dir);
    BoardHistoryList history = SGFParser.parseSgf("(;SZ[19];B[pd];W[dd])", false);
    while (history.next().isPresent()) {}
    AtomicReference<OpeningExplorerPanel> panel = new AtomicReference<>();
    int[] boardRepaints = {0};
    SwingUtilities.invokeAndWait(
        () -> {
          panel.set(
              new OpeningExplorerPanel(dir, () -> history, () -> {}, () -> boardRepaints[0]++));
          panel.get().setOpen(true);
        });
    OpeningExplorerPanel p = panel.get();
    waitFor(() -> p.rowCount() == 2);
    SwingUtilities.invokeAndWait(() -> {});
    int before = boardRepaints[0];
    SwingUtilities.invokeAndWait(
        () -> {
          p.boardChanged();
          p.boardChanged();
          p.boardChanged();
        });
    SwingUtilities.invokeAndWait(() -> assertEquals(before, boardRepaints[0]));
  }

  @Test
  void aPendingQueryDoesNotShowThePreviousStatsInTheNewOrientation() throws Exception {
    Path dir = tmp.resolve("explorer-pending");
    seed(dir);
    // The seeded opening rotated by 180 degrees, so the two positions map moves differently.
    BoardHistoryList history = SGFParser.parseSgf("(;SZ[19];B[dp];W[pp])", false);
    history.next();
    AtomicReference<OpeningExplorerPanel> panel = new AtomicReference<>();
    SwingUtilities.invokeAndWait(
        () -> {
          panel.set(new OpeningExplorerPanel(dir, () -> history, () -> {}, () -> {}));
          panel.get().setOpen(true);
        });
    OpeningExplorerPanel p = panel.get();
    waitFor(() -> p.rowCount() == 1);
    SwingUtilities.invokeAndWait(
        () -> {
          String afterFirstMove = p.rowAt(0).move();
          // Next move: its query cannot answer before this event-thread task ends, but the frame
          // refreshes again meanwhile. Rows and board marks keep naming the old position's moves.
          history.next();
          p.boardChanged();
          p.boardChanged();
          assertEquals(afterFirstMove, p.rowAt(0).move());
          OpeningExplorerMarks.Mark mark = p.marks().marks().get(0);
          assertEquals(afterFirstMove, Board.convertCoordinatesToName(mark.x(), mark.y()));
        });
    waitFor(() -> p.rowCount() == 2);
  }
}
