package featurecat.lizzie.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The marks a player puts on the board (letters, numbers, circles, crosses, squares, triangles), as
 * the properties of a move hold them. Setup stones are such lists too, but they are no marks.
 */
public final class SgfMarks {
  private static final String[] KEYS = {"LB", "CR", "SQ", "MA", "TR"};
  private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
  // The places of the Mark menu: 1 letter, 2 circle, 3 cross, 4 square, 5 triangle, 7 number.
  private static final String[] SHAPES = {null, null, "CR", "MA", "SQ", "TR"};

  private SgfMarks() {}

  /** Marks the point as the Mark menu says, or takes away the marks that are there. */
  public static void toggle(Map<String, String> properties, int[] point, int type) {
    if (remove(properties, point)) return;
    String place = SGFParser.asCoord(point);
    if (type == 1) add(properties, "LB", place + ":" + nextLetter(properties));
    else if (type == 7) add(properties, "LB", place + ":" + nextNumber(properties));
    else if (type > 1 && type < SHAPES.length) add(properties, SHAPES[type], place);
  }

  /** The entries of a mark list; a comma inside a label's text does not start a new one. */
  public static String[] entries(String values) {
    return SgfGameText.entries(values);
  }

  /** An entry of a mark list: where it is, and with a label the text as it is to be read. */
  public static String[] parts(String entry) {
    String[] parts = entry.split(":", 2);
    if (parts.length == 2) parts[1] = SgfText.unescape(parts[1]);
    return parts;
  }

  private static boolean remove(Map<String, String> properties, int[] point) {
    boolean removed = false;
    for (String key : KEYS) {
      String value = properties.get(key);
      if (value == null) continue;
      List<String> left = new ArrayList<>();
      for (String entry : entries(value)) {
        int[] place = SGFParser.convertSgfPosToCoord(parts(entry)[0]);
        if (place != null && place[0] == point[0] && place[1] == point[1]) removed = true;
        else if (!entry.isEmpty()) left.add(entry);
      }
      if (left.isEmpty()) properties.remove(key);
      else properties.put(key, String.join(",", left));
    }
    return removed;
  }

  private static void add(Map<String, String> properties, String key, String entry) {
    properties.merge(key, entry, (old, added) -> old + "," + added);
  }

  private static char nextLetter(Map<String, String> properties) {
    int last = -1;
    for (String text : labels(properties)) last = Math.max(last, LETTERS.indexOf(text));
    return LETTERS.charAt(Math.min(last + 1, LETTERS.length() - 1));
  }

  private static int nextNumber(Map<String, String> properties) {
    int last = 0;
    for (String text : labels(properties)) last = Math.max(last, SgfGameText.moveNumber(text));
    return last + 1;
  }

  private static List<String> labels(Map<String, String> properties) {
    List<String> texts = new ArrayList<>();
    for (String entry : entries(properties.getOrDefault("LB", ""))) {
      String[] parts = parts(entry);
      if (parts.length == 2 && !parts[1].isEmpty()) texts.add(parts[1]);
    }
    return texts;
  }
}
