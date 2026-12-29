package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GoPosition;
import java.awt.Color;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PracticeBoardTest {
  private static final int SIZE = 760;

  @TempDir Path folder;

  @Test
  void theLinesHaveTheirNamesLeftOfTheBoardAndUnderIt() throws Exception {
    PracticeBoard board =
        StudyEdt.get(() -> new PracticeBoard(new FakePracticeDesk(folder, () -> null)));
    BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
    StudyEdt.run(
        () -> {
          board.setSize(SIZE, SIZE);
          board.show(new GoPosition(19, 19));
          board.paintComponent(image.createGraphics());
        });
    StudyBoard.Grid grid = board.grid();
    double square = grid.square();
    int near = (int) (square * 0.55);
    int left = (int) grid.left() - near;
    int bottom = (int) grid.y(18 * 19) + near;
    for (int line = 0; line < 19; line++) {
      int x = (int) grid.x(line);
      int y = (int) grid.y(line * 19);
      assertTrue(isInked(image, 0, y - near / 2, left, y + near / 2), "row " + line);
      assertTrue(isInked(image, x - near / 2, bottom, x + near / 2, SIZE), "column " + line);
    }
    assertEquals(18 * 19, board.pointAt(new Point((int) grid.x(0), (int) grid.y(18 * 19))));
    assertTrue(grid.left() >= square * 1.3 && SIZE - grid.x(18) >= square * 0.6);
  }

  @Test
  void aSmallBoardUsesAllItsRoomForTheBoard() throws Exception {
    PracticeBoard board =
        StudyEdt.get(() -> new PracticeBoard(new FakePracticeDesk(folder, () -> null)));
    StudyEdt.run(
        () -> {
          board.setSize(160, 160);
          board.show(new GoPosition(19, 19));
        });
    StudyBoard.Grid grid = board.grid();
    assertEquals(grid.left(), 160 - grid.x(18), 0.01);
    assertEquals(160 / 19.4, grid.square(), 0.01);
  }

  private static boolean isInked(BufferedImage image, int left, int top, int right, int bottom) {
    for (int y = Math.max(0, top); y < Math.min(SIZE, bottom); y++) {
      for (int x = Math.max(0, left); x < Math.min(SIZE, right); x++) {
        Color color = new Color(image.getRGB(x, y));
        if (color.getRed() + color.getGreen() + color.getBlue() < 160) return true;
      }
    }
    return false;
  }
}
