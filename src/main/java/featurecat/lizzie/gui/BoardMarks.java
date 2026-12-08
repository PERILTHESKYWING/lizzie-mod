package featurecat.lizzie.gui;

import java.awt.Graphics2D;

/**
 * Marks a training mode draws over the stones of the main board, such as the AI Coach's hints or
 * Grill Me's game move. One mode owns the board's marks at a time.
 */
interface BoardMarks {
  /**
   * @param left the screen x of the board's first line
   * @param top the screen y of the board's first line
   */
  void paint(Graphics2D graphics, int left, int top, int squareWidth, int squareHeight);
}
