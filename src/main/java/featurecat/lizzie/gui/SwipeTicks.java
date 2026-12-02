package featurecat.lizzie.gui;

/**
 * Ticking rows by swiping: pressing a row flips it, and every row the pointer then passes over
 * while the button is held takes the same state, also rows skipped by a fast movement.
 */
final class SwipeTicks {
  private final boolean[] ticked;
  private boolean paint;
  private int last = -1;

  SwipeTicks(boolean[] ticked) {
    this.ticked = ticked.clone();
  }

  void press(int row) {
    if (row < 0 || row >= ticked.length) return;
    paint = !ticked[row];
    ticked[row] = paint;
    last = row;
  }

  /** The pointer moved over {@code row} with the button held. */
  void drag(int row) {
    if (last < 0 || row < 0 || row >= ticked.length) return;
    for (int r = Math.min(last, row); r <= Math.max(last, row); r++) ticked[r] = paint;
    last = row;
  }

  void release() {
    last = -1;
  }

  boolean swiping() {
    return last >= 0;
  }

  void set(int row, boolean value) {
    ticked[row] = value;
  }

  boolean ticked(int row) {
    return ticked[row];
  }

  int size() {
    return ticked.length;
  }
}
