package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMovesTest;
import java.awt.datatransfer.DataFlavor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HighlightsToolTest implements HighlightsTool.Outlet {
  @TempDir Path folder;

  private final FakeStudyDesk desk =
      new FakeStudyDesk(
          () -> {
            throw new IOException("no engine");
          });
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private BoardHistoryNode mistake;
  private Path copied;
  private Path chosen;

  {
    desk.game.root = root;
    desk.game.current = root;
  }

  @Override
  public void copy(Path file) {
    copied = file;
  }

  @Override
  public Optional<Path> saveAs(String name) {
    chosen = folder.resolve(name);
    return Optional.of(chosen);
  }

  /** Twenty quiet moves, but Black's 11th gives away 15 points. */
  private HighlightsTool open(boolean analysed) throws Exception {
    BoardHistoryNode node = root;
    for (int i = 1; i <= 20; i++) {
      boolean black = i % 2 == 1;
      node = node.add(GameMovesTest.move(3 + i % 5, 3, black, i));
      if (i == 11) mistake = node;
      // The engine speaks for the side to move.
      double lead = i < 11 ? 5 : -10;
      double winrate = i < 11 ? 70 : 15;
      if (analysed) {
        GameMovesTest.analyse(node, 100, black ? 100 - winrate : winrate, black ? -lead : lead);
      }
    }
    HighlightsTool tool = StudyEdt.get(() -> new HighlightsTool(desk, folder.resolve("f"), this));
    StudyEdt.run(tool::opened);
    return tool;
  }

  @Test
  void theFilmTellsTheMomentAndTheRowShowsItOnTheBoard() throws Exception {
    HighlightsTool tool = open(true);
    StudyEdt.run(
        () -> {
          assertFalse(tool.notice().isShown());
          assertEquals(1, tool.list().getComponentCount());
          StudyMoveRow row = (StudyMoveRow) tool.list().getComponent(0);
          assertEquals("11", row.number());
          String black = StudyTexts.get("Study.black");
          assertEquals(StudyTexts.get("Study.reel.turn", black, 15), row.word());
          assertTrue(tool.preview().isRunning());
          tool.closed();
          assertFalse(tool.preview().isRunning(), "nothing moves behind another tool");
        });
  }

  @Test
  void theFilmIsCopiedAsAFileAndSavedWhereAsked() throws Exception {
    HighlightsTool tool = open(true);
    StudyEdt.run(() -> tool.copyButton().doClick());
    StudyEdt.until(() -> copied != null);
    assertEquals("GIF89a", new String(Files.readAllBytes(copied), 0, 6, "ISO-8859-1"));
    assertEquals("Black - White.gif", copied.getFileName().toString());
    assertEquals(
        List.of(copied.toFile()),
        new DesktopOutlet.FileCopy(copied).getTransferData(DataFlavor.javaFileListFlavor));
    StudyEdt.until(() -> tool.saveButton().isEnabled());
    StudyEdt.run(() -> tool.saveButton().doClick());
    String saved = StudyTexts.get("Study.reel.saved", "Black - White.gif");
    StudyEdt.until(() -> tool.said().equals(saved));
    assertTrue(Files.size(chosen) > 1000);
    try (var files = Files.list(folder)) {
      assertEquals(2, files.count(), "no unfinished file is left");
    }
    StudyEdt.run(tool::closed);
  }

  @Test
  void aGameWithoutAnalysisOffersIt() throws Exception {
    HighlightsTool tool = open(false);
    StudyEdt.run(
        () -> {
          assertEquals(StudyTexts.get("Study.noAnalysis"), tool.notice().text());
          assertFalse(tool.preview().isVisible());
          tool.closed();
        });
  }

  @Test
  void theEndIsSaidInWords() {
    assertEquals(StudyTexts.get("Study.count.black", "3.5"), HighlightsTool.result("B+3.50"));
    assertEquals(
        StudyTexts.get("Study.reel.resigned", StudyTexts.get("Study.white")),
        HighlightsTool.result("W+Resign"));
    assertEquals(
        StudyTexts.get("Study.reel.won", StudyTexts.get("Study.white")),
        HighlightsTool.result("W+T"));
    assertEquals(StudyTexts.get("Study.count.draw"), HighlightsTool.result("0"));
    assertEquals("", HighlightsTool.result("?"));
    assertEquals("", HighlightsTool.result(null));
  }

  @Test
  void aRowGoesToItsMove() throws Exception {
    HighlightsTool tool = open(true);
    StudyEdt.run(
        () -> {
          StudyMoveRow row = (StudyMoveRow) tool.list().getComponent(0);
          row.dispatchEvent(
              new java.awt.event.MouseEvent(
                  row, java.awt.event.MouseEvent.MOUSE_PRESSED, 0, 0, 5, 5, 1, false, 1));
          assertSame(mistake, desk.game.current);
          assertTrue(tool.preview().at() > 0);
          tool.closed();
        });
  }
}
