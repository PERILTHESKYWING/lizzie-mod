package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.Stone;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class OwnershipOverlayCacheTest {
  private static final int[] GEOMETRY = {760, 760, 20, 20, 40, 40, 19, 19};

  @Test
  void unchangedInputsKeepTheDrawnOverlay() {
    OwnershipOverlayCache cache = new OwnershipOverlayCache();
    BufferedImage overlay = image();
    List<Double> estimate = estimate();
    Stone[] stones = stones();
    long state = OwnershipOverlayCache.state(false, true, true, false, false, true);
    assertFalse(cache.upToDate(overlay, estimate, stones, state, GEOMETRY));

    cache.remember(overlay, estimate, stones, state, GEOMETRY);
    assertTrue(cache.upToDate(overlay, estimate, stones, state, GEOMETRY.clone()));
    assertTrue(cache.upToDate(overlay, new ArrayList<>(estimate), stones.clone(), state, GEOMETRY));
  }

  @Test
  void anyChangedInputRedraws() {
    OwnershipOverlayCache cache = new OwnershipOverlayCache();
    BufferedImage overlay = image();
    List<Double> estimate = estimate();
    Stone[] stones = stones();
    long state = OwnershipOverlayCache.state(false, true);
    cache.remember(overlay, estimate, stones, state, GEOMETRY);

    List<Double> newEstimate = estimate();
    newEstimate.set(100, -0.75);
    assertFalse(cache.upToDate(overlay, newEstimate, stones, state, GEOMETRY));

    Stone[] newStones = stones();
    newStones[42] = Stone.WHITE;
    assertFalse(cache.upToDate(overlay, estimate, newStones, state, GEOMETRY));

    assertFalse(
        cache.upToDate(
            overlay, estimate, stones, OwnershipOverlayCache.state(true, true), GEOMETRY));

    int[] resized = GEOMETRY.clone();
    resized[4] = 41;
    assertFalse(cache.upToDate(overlay, estimate, stones, state, resized));

    assertFalse(cache.upToDate(image(), estimate, stones, state, GEOMETRY), "image replaced");
    assertFalse(cache.upToDate(null, estimate, stones, state, GEOMETRY));
  }

  @Test
  void inputsChangedInPlaceAreNoticed() {
    OwnershipOverlayCache cache = new OwnershipOverlayCache();
    BufferedImage overlay = image();
    List<Double> estimate = estimate();
    Stone[] stones = stones();
    long state = OwnershipOverlayCache.state(true);
    cache.remember(overlay, estimate, stones, state, GEOMETRY);

    estimate.set(7, 0.99);
    assertFalse(cache.upToDate(overlay, estimate, stones, state, GEOMETRY));
    estimate.set(7, 0.5);
    stones[3] = Stone.BLACK;
    assertFalse(cache.upToDate(overlay, estimate, stones, state, GEOMETRY));
  }

  @Test
  void eachOptionHasItsOwnBit() {
    assertNotEquals(
        OwnershipOverlayCache.state(true, false, false),
        OwnershipOverlayCache.state(false, true, false));
    assertNotEquals(
        OwnershipOverlayCache.state(false, false, true), OwnershipOverlayCache.state(false, false));
  }

  private static BufferedImage image() {
    return new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
  }

  private static List<Double> estimate() {
    List<Double> estimate = new ArrayList<>();
    for (int i = 0; i < 361; i++) estimate.add(i % 3 == 0 ? 0.5 : -0.25);
    return estimate;
  }

  private static Stone[] stones() {
    Stone[] stones = new Stone[361];
    Arrays.fill(stones, Stone.EMPTY);
    return stones;
  }
}
