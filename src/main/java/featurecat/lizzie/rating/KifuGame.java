package featurecat.lizzie.rating;

import featurecat.lizzie.explorer.SgfReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One game record as the rating reads it: board size, komi, rules, whether it starts from a
 * handicap or set-up position, and the main line's moves in GTP coordinates ("Q16", "pass").
 *
 * @param moves each move as {@code {"B" or "W", coordinate}}
 */
public record KifuGame(
    int size, double komi, String rules, boolean setup, int totalMoves, List<String[]> moves) {
  static final String COLUMNS = "ABCDEFGHJKLMNOPQRSTUVWXYZ";

  public KifuGame {
    moves = List.copyOf(moves);
  }

  /**
   * Reads the first game of an SGF text.
   *
   * @throws IllegalArgumentException when the text holds no readable game
   */
  public static KifuGame parse(String sgf) {
    List<SgfReader.Node> games = SgfReader.parse(sgf == null ? "" : sgf);
    if (games.isEmpty()) throw new IllegalArgumentException("No game in the record");
    SgfReader.Node root = games.get(0);
    int size = size(root.first("SZ"));
    String rules = rules(root.first("RU"));
    boolean setup = number(root.first("HA")) > 0;
    List<String[]> moves = new ArrayList<>();
    for (SgfReader.Node n = root;
        n != null;
        n = n.children().isEmpty() ? null : n.children().get(0)) {
      if (n.has("AB") || n.has("AW") || n.has("AE")) setup = true;
      String color = n.has("B") ? "B" : n.has("W") ? "W" : null;
      if (color == null) continue;
      moves.add(new String[] {color, gtp(n.first(color), size)});
    }
    return new KifuGame(size, komi(root.first("KM"), rules), rules, setup, moves.size(), moves);
  }

  /** KataGo's name for the record's rules: Japanese and Korean records count territory. */
  static String rules(String ru) {
    String r = ru == null ? "" : ru.toLowerCase(Locale.ROOT);
    if (r.contains("jap") || r.contains("日")) return "japanese";
    if (r.contains("kor") || r.contains("韩") || r.contains("韓")) return "korean";
    return "chinese";
  }

  /**
   * The komi in points. Fox writes KM[375] for 3.75 stones (7.5 points), other servers write
   * centipoints such as KM[650]; the strength model's own analysis script reads them the same way.
   * Chinese records give stones too, KM[3.75] or the older KM[2.75]: points are whole or half, so a
   * quarter is always half a komi (KataGo refuses the game otherwise).
   */
  static double komi(String km, String rules) {
    boolean territory = !"chinese".equals(rules);
    double fallback = territory ? 6.5 : 7.5;
    if (km == null || km.isBlank()) return fallback;
    double komi;
    try {
      komi = Double.parseDouble(km.trim());
    } catch (NumberFormatException e) {
      return fallback;
    }
    if (Double.isNaN(komi) || Double.isInfinite(komi)) return fallback;
    if (Math.abs(komi) > 100) komi = Math.abs(komi) <= 400 && !territory ? komi / 50 : komi / 100;
    if (Math.abs(komi % 0.5) == 0.25) komi *= 2;
    return Math.round(komi * 2) / 2.0;
  }

  private static int size(String sz) {
    if (sz == null || sz.isBlank()) return 19;
    String s = sz.contains(":") ? sz.substring(0, sz.indexOf(':')) : sz;
    int n = number(s);
    return n > 0 ? n : 19;
  }

  private static int number(String s) {
    if (s == null) return 0;
    try {
      return Integer.parseInt(s.trim());
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  /** An SGF point as a GTP coordinate; "" and "tt" (on boards up to 19) are passes. */
  static String gtp(String point, int size) {
    if (point == null || point.length() < 2) return "pass";
    int x = Character.toLowerCase(point.charAt(0)) - 'a';
    int y = Character.toLowerCase(point.charAt(1)) - 'a';
    if (x < 0 || y < 0 || x >= size || y >= size || size > COLUMNS.length()) return "pass";
    return COLUMNS.charAt(x) + Integer.toString(size - y);
  }
}
