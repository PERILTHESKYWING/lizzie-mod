package featurecat.lizzie.gui;

import java.awt.Graphics;

/** The corner of a board's grid in the theme page's preview, running on past the picture's edge. */
final class ThemePreviewGrid {
  private ThemePreviewGrid() {}

  /**
   * Draws the lines of a {@code columns} x {@code rows} board whose top left point is at ({@code
   * x}, {@code y}), as far as they show in a picture of {@code width} x {@code height}.
   */
  static void paint(
      Graphics g, int x, int y, int square, int columns, int rows, int width, int height) {
    int right = Math.min(width, x + square * (columns - 1));
    int bottom = Math.min(height, y + square * (rows - 1));
    for (int row = 0; row < rows; row++) {
      g.drawLine(x, y + square * row, right, y + square * row);
    }
    for (int column = 0; column < columns; column++) {
      g.drawLine(x + square * column, y, x + square * column, bottom);
    }
  }
}
