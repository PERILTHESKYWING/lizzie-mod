package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class StudyBoardTest {
  private static final int EMPTY = 5 * 19 + 5;
  private static final int STONE = 5 * 19 + 6;

  /** Points are 20 pixels apart, the first at 20, 20. */
  private static int at(BufferedImage picture, int point, int dx, int dy) {
    return picture.getRGB(20 + point % 19 * 20 + dx, 20 + point / 19 * 20 + dy);
  }

  @Test
  void stonesInAnAreaKeepTheirColourAndGetASquare() throws Exception {
    BufferedImage picture = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(
        () -> {
          StudyBoard board =
              new StudyBoard(() -> new StudyBoard.Grid(20, 20, 20, 20, 19), (black, size) -> null)
                  .over(point -> point == STONE);
          board.setSize(400, 400);
          board.area(List.of(EMPTY, STONE), Color.RED, 0).settle();
          Graphics2D g = picture.createGraphics();
          board.paint(g);
          g.dispose();
        });
    int black = Color.BLACK.getRGB();
    assertNotEquals(black, at(picture, EMPTY, 6, 0), "the wash covers the empty point");
    assertEquals(black, at(picture, STONE, 6, 0), "and leaves the stone out");
    assertEquals(Color.RED.getRGB(), at(picture, STONE, 0, 0));
    assertEquals(black, at(picture, EMPTY + 40, 0, 0));
  }

  @Test
  void aStoneOfTheLineLiesOnTheArea() throws Exception {
    BufferedImage picture = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(
        () -> {
          StudyBoard board =
              new StudyBoard(() -> new StudyBoard.Grid(20, 20, 20, 20, 19), (black, size) -> null);
          board.setSize(400, 400);
          board.stone(EMPTY, false, null, 0).area(List.of(EMPTY), Color.RED, 300).settle();
          Graphics2D g = picture.createGraphics();
          board.paint(g);
          g.dispose();
        });
    Color stone = new Color(at(picture, EMPTY, 4, 0));
    assertEquals(stone.getRed(), stone.getGreen(), 4, "no red on the white stone");
  }

  @Test
  void theDrawingFollowsABoardThatMovedWithTheWindow() throws Exception {
    Rectangle[] below = {new Rectangle(0, 0, 400, 400)};
    StudyBoard board =
        new StudyBoard(() -> new StudyBoard.Grid(20, 20, 20, 20, 19), (black, size) -> null)
            .at(() -> below[0]);
    BufferedImage picture = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(
        () -> {
          board.ring(EMPTY, Color.RED, 0).play(below[0]);
          board.settle();
          below[0] = new Rectangle(30, 10, 300, 300);
          board.paint(picture.createGraphics());
        });
    SwingUtilities.invokeAndWait(() -> assertEquals(below[0], board.getBounds()));
  }

  /** Plates with a year on them at these points, beside the stone at STONE. */
  private static BufferedImage plates(int... points) throws Exception {
    BufferedImage picture = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(
        () -> {
          StudyBoard board =
              new StudyBoard(() -> new StudyBoard.Grid(20, 20, 20, 20, 19), (black, size) -> null)
                  .over(point -> point == STONE);
          board.setSize(400, 400);
          for (int point : points) board.tag(point, "1850", Color.RED, Color.RED, 0);
          board.settle();
          Graphics2D g = picture.createGraphics();
          board.paint(g);
          g.dispose();
        });
    return picture;
  }

  @Test
  void aWidePlateLeavesTheStoneBesideItAlone() throws Exception {
    int black = Color.BLACK.getRGB();
    int free = EMPTY + 38;
    assertNotEquals(black, at(plates(free), free, 12, 0), "a free plate is as wide as its word");
    BufferedImage both = plates(EMPTY, free);
    assertEquals(Color.RED.getRGB(), at(both, EMPTY, 0, 0));
    assertEquals(black, at(both, EMPTY, 12, 0), "nothing on the stone");
    assertEquals(black, at(both, free, 12, 0), "all plates are the same size");
  }
}
