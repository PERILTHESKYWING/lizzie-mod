package featurecat.lizzie.gui;

import java.awt.Rectangle;

/**
 * Where everything of a fight stands in the room there is: the scenery with the boss, the board,
 * and the card with the words and buttons. Wide windows have the board on the right and the scenery
 * behind everything; on a phone the three lie one below the other.
 *
 * @param scene the part of the scenery nothing covers: the boss stays inside it
 * @param card the solid ground for all words
 * @param low whether the boss stands on the ground, below its card, and not in the sky above it
 */
record BossView(
    int width, int height, Rectangle scene, Rectangle board, Rectangle card, boolean low) {
  /** Narrower than this it is a phone. */
  private static final int SLIM = 720;

  private static final int GAP = 24;
  private static final int CARD = 420;

  static BossView of(int width, int height, boolean low) {
    if (width < SLIM) {
      int side = Math.min(width, height - 230);
      int left = height - side;
      int scene = Math.max(72, Math.min(230, left * 42 / 100));
      return new BossView(
          width,
          height,
          new Rectangle(0, 0, width, scene),
          new Rectangle((width - side) / 2, scene, side, side),
          new Rectangle(0, scene + side, width, height - scene - side),
          low);
    }
    int side = Math.min(height - 2 * GAP, width - 3 * GAP - 340);
    int left = width - side - 3 * GAP;
    int card = Math.min(left, 520);
    int high = Math.min(height * 46 / 100, CARD);
    return new BossView(
        width,
        height,
        new Rectangle(0, low ? high + GAP : 0, left + 2 * GAP, height - high - GAP),
        new Rectangle(width - side - GAP, (height - side) / 2, side, side),
        new Rectangle(GAP + (left - card) / 2, low ? GAP : height - high - GAP, card, high),
        low);
  }

  boolean isSlim() {
    return width < SLIM;
  }

  /** The solid band of a film for its words, where the boss is not. */
  Rectangle band() {
    int high = isSlim() ? 132 : Math.max(110, height * 15 / 100);
    return new Rectangle(0, low && !isSlim() ? 0 : height - high, width, high);
  }
}
