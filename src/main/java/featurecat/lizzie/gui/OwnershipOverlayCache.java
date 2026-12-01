package featurecat.lizzie.gui;

import featurecat.lizzie.rules.Stone;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Remembers what the board's ownership (territory estimate) overlay was last drawn from.
 *
 * <p>The overlay is a board-sized image. The renderer used to allocate and fill a new one on every
 * repaint while the estimate was shown, several times a second during analysis, although the
 * estimate only changes when the engine sends new ownership data or the position changes. Each of
 * those images is a large allocation that the garbage collector has to deal with.
 *
 * <p>{@link #upToDate} answers whether the overlay on screen is still the one drawn from equal
 * inputs. The inputs are copied when remembered, so an estimate list or stone array changed in
 * place is still noticed. The overlay is also redrawn when someone else replaced the image in the
 * meantime. Event thread only.
 */
final class OwnershipOverlayCache {
  private BufferedImage drawn;
  private List<Double> estimate = List.of();
  private Stone[] stones = new Stone[0];
  private long state = -1;
  private int[] geometry = new int[0];

  /** Packs the boolean drawing options into one value for {@link #upToDate}. */
  static long state(boolean... flags) {
    long state = 0;
    for (int i = 0; i < flags.length; i++) {
      if (flags[i]) state |= 1L << i;
    }
    return state;
  }

  /**
   * True when {@code shown} is the overlay remembered last and it was drawn from inputs equal to
   * these.
   */
  boolean upToDate(
      BufferedImage shown, List<Double> estimate, Stone[] stones, long state, int[] geometry) {
    return shown != null
        && shown == drawn
        && this.state == state
        && Arrays.equals(this.geometry, geometry)
        && Arrays.equals(this.stones, stones)
        && this.estimate.equals(estimate);
  }

  /** Records that {@code drawn} was just drawn from these inputs. */
  void remember(
      BufferedImage drawn, List<Double> estimate, Stone[] stones, long state, int[] geometry) {
    this.drawn = drawn;
    this.estimate = new ArrayList<>(estimate);
    this.stones = stones.clone();
    this.state = state;
    this.geometry = geometry.clone();
  }
}
