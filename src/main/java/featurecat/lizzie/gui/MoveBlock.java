package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Graphics2D;

/**
 * The small square that marks where a click would play while playing against the engine. It is
 * painted straight onto the board instead of through a transparent board-sized image, which used to
 * be allocated on every mouse move and blended over the whole board on every frame.
 *
 * @param x left edge relative to the board image
 * @param y top edge relative to the board image
 */
record MoveBlock(int x, int y, int size, Color color) {
  /** The block centred on a point; {@code size} is the square's side. */
  static MoveBlock centredOn(int centreX, int centreY, int halfSize, int size, boolean black) {
    return new MoveBlock(
        centreX - halfSize, centreY - halfSize, size, black ? Color.BLACK : Color.WHITE);
  }

  /** Paints {@code block} (nothing when null) at the board's origin, keeping {@code g}'s colour. */
  static void paint(MoveBlock block, Graphics2D g, int originX, int originY) {
    if (block == null || block.size <= 0) return;
    Color previous = g.getColor();
    g.setColor(block.color);
    g.fillRect(originX + block.x, originY + block.y, block.size, block.size);
    g.setColor(previous);
  }
}
