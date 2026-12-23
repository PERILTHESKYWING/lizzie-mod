package featurecat.lizzie.study;

import featurecat.lizzie.explorer.GoPosition;
import java.util.Collection;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A question for KataGo's analysis engine about one position. Every step returns a new query, so
 * one position can be asked about in several ways: with a move played first, limited to some moves,
 * or as a player of some rank would see it.
 */
public final class StudyQuery {
  private static final String COLUMNS = "ABCDEFGHJKLMNOPQRSTUVWXYZ";

  private final JSONObject json;

  private StudyQuery(JSONObject json) {
    this.json = json;
  }

  /**
   * The position of an analysis request (its stones, moves, rules, komi and board size), without
   * what else that request asked for.
   */
  public static StudyQuery of(JSONObject request) {
    JSONObject json = new JSONObject();
    for (String key :
        List.of(
            "initialStones",
            "initialPlayer",
            "moves",
            "rules",
            "komi",
            "boardXSize",
            "boardYSize")) {
      if (request.has(key)) json.put(key, copy(request.get(key)));
    }
    if (!json.has("moves")) json.put("moves", new JSONArray());
    json.put("overrideSettings", new JSONObject().put("reportAnalysisWinratesAs", "SIDETOMOVE"));
    return new StudyQuery(json);
  }

  /** The stones on {@code position}, with no history, for its side to move. */
  public static StudyQuery of(GoPosition position, String rules, double komi) {
    JSONArray stones = new JSONArray();
    int size = position.width() * position.height();
    for (int i = 0; i < size; i++) {
      byte stone = position.get(i);
      if (stone == GoPosition.EMPTY) continue;
      stones.put(
          new JSONArray()
              .put(stone == GoPosition.BLACK ? "B" : "W")
              .put(name(i, position.width(), position.height())));
    }
    return of(
        new JSONObject()
            .put("initialStones", stones)
            .put("initialPlayer", position.isBlackToMove() ? "B" : "W")
            .put("rules", rules)
            .put("komi", komi)
            .put("boardXSize", position.width())
            .put("boardYSize", position.height()));
  }

  /** The name of a point, such as "Q16"; {@link GoPosition#PASS} is "pass". */
  public static String name(int point, int width, int height) {
    if (point < 0) return "pass";
    return COLUMNS.charAt(point % width) + String.valueOf(height - point / width);
  }

  /** The point {@link #name} named, or {@link GoPosition#PASS} for a pass or no point. */
  public static int point(String name, int width, int height) {
    if (name == null || name.length() < 2) return GoPosition.PASS;
    int x = COLUMNS.indexOf(Character.toUpperCase(name.charAt(0)));
    int row;
    try {
      row = Integer.parseInt(name.substring(1).trim());
    } catch (NumberFormatException e) {
      return GoPosition.PASS;
    }
    int y = height - row;
    return x < 0 || x >= width || y < 0 || y >= height ? GoPosition.PASS : y * width + x;
  }

  public int width() {
    return json.getInt("boardXSize");
  }

  public int height() {
    return json.getInt("boardYSize");
  }

  /** The side to move after the query's moves. */
  public boolean blackToMove() {
    JSONArray moves = json.getJSONArray("moves");
    if (moves.isEmpty()) return !"W".equalsIgnoreCase(json.optString("initialPlayer", "B"));
    return !"B".equalsIgnoreCase(moves.getJSONArray(moves.length() - 1).getString(0));
  }

  /** How many moves lead to the position asked about. */
  public int moveCount() {
    return json.getJSONArray("moves").length();
  }

  public StudyQuery visits(int visits) {
    return with("maxVisits", Math.max(1, visits));
  }

  /** Also asks who will own each point. */
  public StudyQuery ownership() {
    return with("includeOwnership", true);
  }

  /** Also asks how likely the network finds each move. */
  public StudyQuery policy() {
    return with("includePolicy", true);
  }

  /** Also asks how likely a player of {@code profile} plays each move; needs the human network. */
  public StudyQuery human(String profile) {
    StudyQuery next = policy();
    next.json.getJSONObject("overrideSettings").put("humanSLProfile", profile);
    return next;
  }

  /** One of KataGo's settings for this query only. */
  public StudyQuery setting(String key, Object value) {
    StudyQuery next = copy();
    next.json.getJSONObject("overrideSettings").put(key, value);
    return next;
  }

  /** The position before the last {@code count} moves. */
  public StudyQuery before(int count) {
    JSONArray moves = json.getJSONArray("moves");
    return upTo(Math.max(0, moves.length() - count));
  }

  /** The position after the first {@code count} moves. */
  public StudyQuery upTo(int count) {
    StudyQuery next = copy();
    JSONArray moves = next.json.getJSONArray("moves");
    while (moves.length() > count) moves.remove(moves.length() - 1);
    return next;
  }

  /** The position after {@code move} by the side to move. */
  public StudyQuery play(String move) {
    StudyQuery next = copy();
    next.json
        .getJSONArray("moves")
        .put(new JSONArray().put(blackToMove() ? "B" : "W").put(move));
    return next;
  }

  /** Only these first moves are searched. */
  public StudyQuery only(Collection<String> moves) {
    return with(
        "allowMoves",
        new JSONArray()
            .put(
                new JSONObject()
                    .put("player", blackToMove() ? "B" : "W")
                    .put("moves", new JSONArray(moves))
                    .put("untilDepth", 1)));
  }

  public StudyQuery only(String... moves) {
    return only(List.of(moves));
  }

  /** The request as sent, without its id. */
  public JSONObject json() {
    return new JSONObject(json.toString());
  }

  private StudyQuery with(String key, Object value) {
    StudyQuery next = copy();
    next.json.put(key, value);
    return next;
  }

  private StudyQuery copy() {
    return new StudyQuery(json());
  }

  private static Object copy(Object value) {
    if (value instanceof JSONObject o) return new JSONObject(o.toString());
    if (value instanceof JSONArray a) return new JSONArray(a.toString());
    return value;
  }
}
