package featurecat.lizzie.gui;

import java.awt.Graphics2D;
import java.awt.Rectangle;

/**
 * The boss in the scenery. Its picture is the bar of the fight: how it stands there says how the
 * fight goes. It only moves when the fight does.
 */
interface BossFigure {
  /**
   * How the fight goes.
   *
   * @param progress from 0 at the start to 1 at the win, below 0 when it goes the boss's way
   * @param measure the lead in points, or how sure the life or death they fight for is
   * @param strike from 0 to 1 while the boss plays a move that hurts, else 0
   * @param hit from 0 to 1 while a good move of the player's reaches it, else 0
   */
  record Mood(double progress, double measure, double strike, double hit) {}

  /** Whether the boss stands on the ground: then the card is above it on a wide stage. */
  default boolean isLow() {
    return false;
  }

  /** The painting behind everything. */
  String scenery();

  /** Which part of the painting shows when the window is wider or higher, from 0 to 1. */
  default double across() {
    return 0.5;
  }

  default double down() {
    return 0.5;
  }

  /** Where the whole painting lies on the stage, so that what matters is beside the board. */
  default Rectangle frame(BossArt art, BossView view) {
    int height = view.isSlim() ? view.scene().height : view.height();
    return art.covering(scenery(), view.width(), height, across(), down());
  }

  /** Draws the boss, inside {@link BossView#scene}: the part of the scenery nothing covers. */
  void paint(Graphics2D g, BossArt art, BossView view, Mood mood);
}
