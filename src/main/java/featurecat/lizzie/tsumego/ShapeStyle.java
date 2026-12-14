package featurecat.lizzie.tsumego;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How much a shape looks like a real problem. The table gives, for each 3x3 neighbourhood of a
 * point, how much more often it shows up in 5d and harder problems than in random sketches (a
 * log-odds weight), and a shape scores the mean weight over its stones' box plus one line.
 *
 * <p>Neighbourhoods are colour-blind (a shape and its colour swap count the same, because problems
 * come with either colour to play) and fold the 8 board symmetries together. A key is the 9 points
 * row by row ({@code #} off the board, {@code .} empty, {@code X} and {@code O} stones) and the
 * point's line from the nearest edge, counted from 0 and capped at 3. The table holds counts only;
 * no problem is stored in it.
 */
final class ShapeStyle {
  private static final String RESOURCE = "/tsumego/shape-style.txt";

  private static volatile ShapeStyle standard;

  private final Map<String, Float> weights;
  private final float unseen;

  private ShapeStyle(Map<String, Float> weights, float unseen) {
    this.weights = weights;
    this.unseen = unseen;
  }

  /** The table that ships with the program. */
  static ShapeStyle standard() {
    ShapeStyle s = standard;
    if (s == null) {
      synchronized (ShapeStyle.class) {
        s = standard;
        if (s == null) {
          s = load();
          standard = s;
        }
      }
    }
    return s;
  }

  private static ShapeStyle load() {
    try (InputStream in = ShapeStyle.class.getResourceAsStream(RESOURCE)) {
      if (in == null) {
        throw new IOException("missing " + RESOURCE);
      }
      BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
      List<String> lines = new ArrayList<>();
      for (String line = reader.readLine(); line != null; line = reader.readLine()) {
        lines.add(line);
      }
      return parse(lines);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Reads a table: a {@code default <weight>} line for unseen keys, then {@code <key> <weight>}.
   */
  static ShapeStyle parse(List<String> lines) {
    Map<String, Float> weights = new HashMap<>();
    float unseen = 0;
    for (String line : lines) {
      int space = line.lastIndexOf(' ');
      if (space <= 0) {
        continue;
      }
      String key = line.substring(0, space);
      float w = Float.parseFloat(line.substring(space + 1));
      if (key.equals("default")) {
        unseen = w;
      } else {
        weights.put(key, w);
      }
    }
    return new ShapeStyle(weights, unseen);
  }

  /**
   * The mean weight over the points of the stones' box grown by one line, on a {@code size} x
   * {@code size} board given row by row; 0 for an empty board.
   */
  double score(byte[] stones, int size) {
    int minX = size, minY = size, maxX = -1, maxY = -1;
    for (int y = 0; y < size; y++) {
      for (int x = 0; x < size; x++) {
        if (stones[y * size + x] != TsumegoPosition.EMPTY) {
          minX = Math.min(minX, x);
          minY = Math.min(minY, y);
          maxX = Math.max(maxX, x);
          maxY = Math.max(maxY, y);
        }
      }
    }
    if (maxX < 0) {
      return 0;
    }
    double sum = 0;
    int n = 0;
    for (int y = Math.max(0, minY - 1); y <= Math.min(size - 1, maxY + 1); y++) {
      for (int x = Math.max(0, minX - 1); x <= Math.min(size - 1, maxX + 1); x++) {
        Float w = weights.get(key(stones, size, x, y));
        sum += w == null ? unseen : w;
        n++;
      }
    }
    return sum / n;
  }

  /** The colour-blind, symmetry-folded key of the neighbourhood of (x, y). */
  static String key(byte[] stones, int size, int x, int y) {
    String best = null;
    char[] plain = new char[9];
    char[] swapped = new char[9];
    for (int t = 0; t < 8; t++) {
      int k = 0;
      for (int dy = -1; dy <= 1; dy++) {
        for (int dx = -1; dx <= 1; dx++) {
          int fx = dx;
          int fy = dy;
          if ((t & 4) != 0) {
            fx = dy;
            fy = dx;
          }
          if ((t & 1) != 0) {
            fx = -fx;
          }
          if ((t & 2) != 0) {
            fy = -fy;
          }
          char c = cell(stones, size, x + fx, y + fy);
          plain[k] = c;
          swapped[k] = c == 'X' ? 'O' : c == 'O' ? 'X' : c;
          k++;
        }
      }
      String a = new String(plain);
      String b = new String(swapped);
      String m = a.compareTo(b) <= 0 ? a : b;
      if (best == null || m.compareTo(best) < 0) {
        best = m;
      }
    }
    int line = Math.min(Math.min(x, y), Math.min(size - 1 - x, size - 1 - y));
    return best + Math.min(line, 3);
  }

  private static char cell(byte[] stones, int size, int x, int y) {
    if (x < 0 || y < 0 || x >= size || y >= size) {
      return '#';
    }
    byte s = stones[y * size + x];
    return s == TsumegoPosition.BLACK ? 'X' : s == TsumegoPosition.WHITE ? 'O' : '.';
  }
}
