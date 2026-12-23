package featurecat.lizzie.study;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntToDoubleFunction;
import org.json.JSONArray;
import org.json.JSONObject;

/** An engine that answers what the test tells it to, on the asking thread. */
public final class FakeEngine implements StudyEngine.Link {
  public final List<JSONObject> asked = Collections.synchronizedList(new ArrayList<>());
  public volatile boolean closed;
  private final Function<JSONObject, JSONObject> answers;

  public FakeEngine(Function<JSONObject, JSONObject> answers) {
    this.answers = answers;
  }

  @Override
  public JSONObject request(JSONObject query, Duration timeout) {
    asked.add(query);
    return answers.apply(query);
  }

  @Override
  public void close() {
    closed = true;
  }

  /** The human profile a query asks for, or "". */
  public static String profile(JSONObject query) {
    return query.getJSONObject("overrideSettings").optString("humanSLProfile");
  }

  /** The only first move a query allows, or "". */
  public static String only(JSONObject query) {
    JSONArray allowed = query.optJSONArray("allowMoves");
    return allowed == null ? "" : allowed.getJSONObject(0).getJSONArray("moves").getString(0);
  }

  /** An answer with a lead and nothing else. */
  public static JSONObject lead(double lead) {
    return new JSONObject()
        .put(
            "rootInfo",
            new JSONObject().put("visits", 1).put("winrate", 0.5).put("scoreLead", lead))
        .put("moveInfos", new JSONArray());
  }

  /** An answer whose human policy gives the named moves their share. */
  public static JSONObject human(Object... movesAndShares) {
    Map<Integer, Double> shares = new HashMap<>();
    for (int i = 0; i < movesAndShares.length; i += 2) {
      shares.put(
          StudyQuery.point((String) movesAndShares[i], 19, 19),
          ((Number) movesAndShares[i + 1]).doubleValue());
    }
    JSONArray policy = new JSONArray();
    for (int i = 0; i <= 361; i++) policy.put(shares.getOrDefault(i, 0.0));
    return lead(0).put("humanPolicy", policy);
  }

  /** A move of an answer: its visits, its lead, and the line that follows it. */
  public static JSONObject move(String move, int visits, double lead, String... line) {
    JSONArray pv = new JSONArray().put(move);
    for (String next : line) pv.put(next);
    return new JSONObject()
        .put("move", move)
        .put("visits", visits)
        .put("winrate", 0.5)
        .put("scoreLead", lead)
        .put("pv", pv);
  }

  /** An answer with moves, a policy of 1% on every point, and who owns each point. */
  public static JSONObject answer(IntToDoubleFunction ownership, JSONObject... moves) {
    JSONObject answer = lead(moves.length == 0 ? 0 : moves[0].getDouble("scoreLead"));
    JSONArray infos = answer.getJSONArray("moveInfos");
    for (JSONObject move : moves) infos.put(move);
    JSONArray owners = new JSONArray();
    JSONArray policy = new JSONArray();
    for (int i = 0; i < 361; i++) {
      owners.put(ownership.applyAsDouble(i));
      policy.put(0.0001);
    }
    return answer.put("ownership", owners).put("policy", policy.put(0.0001));
  }

  /** The moves played in a query after {@code from}, such as "pass D4". */
  public static String played(JSONObject query, int from) {
    StringBuilder moves = new StringBuilder();
    JSONArray all = query.getJSONArray("moves");
    for (int i = from; i < all.length(); i++) {
      moves.append(moves.isEmpty() ? "" : " ").append(all.getJSONArray(i).getString(1));
    }
    return moves.toString();
  }
}
