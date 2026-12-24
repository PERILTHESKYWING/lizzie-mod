package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GoPosition;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Stones of one colour joined on the board, and the empty points next to them.
 *
 * @param stones the points of the stones
 * @param liberties the empty points around them
 */
public record Chain(byte colour, Set<Integer> stones, Set<Integer> liberties) {

  /** The chain at {@code point}, or null when there is no stone. */
  public static Chain at(GoPosition position, int point) {
    byte colour = position.get(point);
    if (colour == GoPosition.EMPTY) return null;
    Set<Integer> stones = new TreeSet<>();
    Set<Integer> liberties = new TreeSet<>();
    ArrayDeque<Integer> open = new ArrayDeque<>();
    open.add(point);
    stones.add(point);
    while (!open.isEmpty()) {
      for (int next : neighbours(open.poll(), position.width(), position.height())) {
        byte there = position.get(next);
        if (there == GoPosition.EMPTY) liberties.add(next);
        else if (there == colour && stones.add(next)) open.add(next);
      }
    }
    return new Chain(colour, stones, liberties);
  }

  /** Every chain on the board. */
  public static List<Chain> all(GoPosition position) {
    List<Chain> all = new ArrayList<>();
    boolean[] seen = new boolean[position.width() * position.height()];
    for (int p = 0; p < seen.length; p++) {
      if (seen[p] || position.get(p) == GoPosition.EMPTY) continue;
      Chain chain = at(position, p);
      for (int stone : chain.stones()) seen[stone] = true;
      all.add(chain);
    }
    return all;
  }

  static List<Integer> neighbours(int point, int width, int height) {
    List<Integer> next = new ArrayList<>(4);
    int x = point % width;
    int y = point / width;
    if (x > 0) next.add(point - 1);
    if (x < width - 1) next.add(point + 1);
    if (y > 0) next.add(point - width);
    if (y < height - 1) next.add(point + width);
    return next;
  }
}
