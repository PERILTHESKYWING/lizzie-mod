package featurecat.lizzie.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Letters, numbers and signs put on the points of a position, kept as its SGF properties. */
public final class Markup {
  private static final List<String> MARKS = List.of("LB", "CR", "MA", "SQ", "TR");

  private Markup() {}

  /**
   * A click on a point: takes the marks there away, or puts one of this kind on it.
   *
   * @param kind 1 letter, 2 circle, 3 cross, 4 square, 5 triangle, 6 eraser, 7 number
   */
  public static void click(Map<String, String> properties, int[] point, int kind) {
    if (remove(properties, point)) return;
    String at = SGFParser.asCoord(point);
    switch (kind) {
      case 1 -> add(properties, "LB", at + ":" + nextLetter(properties));
      case 2 -> add(properties, "CR", at);
      case 3 -> add(properties, "MA", at);
      case 4 -> add(properties, "SQ", at);
      case 5 -> add(properties, "TR", at);
      case 7 -> add(properties, "LB", at + ":" + nextNumber(properties));
      default -> {}
    }
  }

  private static void add(Map<String, String> properties, String key, String entry) {
    properties.merge(key, entry, (old, more) -> old.isBlank() ? more : old + "," + more);
  }

  private static boolean remove(Map<String, String> properties, int[] point) {
    boolean removed = false;
    for (String key : MARKS) {
      String values = properties.get(key);
      if (values == null) continue;
      List<String> left = new ArrayList<>();
      for (String entry : SgfGameText.entries(values)) {
        if (isAt(entry, point)) removed = true;
        else if (!entry.isBlank()) left.add(entry);
      }
      if (left.isEmpty()) properties.remove(key);
      else properties.put(key, String.join(",", left));
    }
    return removed;
  }

  private static boolean isAt(String entry, int[] point) {
    int[] at = SGFParser.convertSgfPosToCoord(entry.split(":", 2)[0]);
    return at != null && at[0] == point[0] && at[1] == point[1];
  }

  private static List<String> labels(Map<String, String> properties) {
    List<String> labels = new ArrayList<>();
    for (String entry : SgfGameText.entries(properties.getOrDefault("LB", ""))) {
      int colon = entry.indexOf(':');
      if (colon >= 0) labels.add(entry.substring(colon + 1));
    }
    return labels;
  }

  /** The letter after the last one on the board: A to Z, then a to z. */
  private static char nextLetter(Map<String, String> properties) {
    char last = 'A' - 1;
    for (String label : labels(properties)) {
      if (label.matches("[A-Za-z]") && label.charAt(0) > last) last = label.charAt(0);
    }
    if (last == 'Z') return 'a';
    return last == 'z' ? 'z' : (char) (last + 1);
  }

  private static int nextNumber(Map<String, String> properties) {
    int last = 0;
    for (String label : labels(properties)) {
      if (label.matches("\\d{1,8}")) last = Math.max(last, Integer.parseInt(label));
    }
    return last + 1;
  }
}
