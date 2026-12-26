package featurecat.lizzie.analysis;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.training.PositionReview;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Reads what KataGo's analysis engine says with a HumanSL model: how often players of the rank play
 * each move, and the review of a position.
 */
final class HumanSlAnswers {
  private HumanSlAnswers() {}

  /** The odds of the rank's moves in {@code response}, in whichever form, or null. */
  static Object humanPolicy(JSONObject response) {
    if (response.has("humanPolicy")) {
      return response.get("humanPolicy");
    }
    JSONObject rootInfo = response.optJSONObject("rootInfo");
    if (rootInfo != null && rootInfo.has("humanPolicy")) {
      return rootInfo.get("humanPolicy");
    }
    return null;
  }

  /**
   * The moves with their odds, those on a stone left out.
   *
   * @param stones the position column by column, or null to keep every move
   */
  static List<HumanLikeMoveSelector.Candidate> policyMoves(
      Object policy, int boardWidth, int boardHeight, Stone[] stones, boolean allowPass) {
    ArrayList<HumanLikeMoveSelector.Candidate> moves =
        new ArrayList<HumanLikeMoveSelector.Candidate>();
    if (policy instanceof JSONArray) {
      JSONArray array = (JSONArray) policy;
      if (isNumeric(array)) {
        int boardArea = boardWidth * boardHeight;
        for (int i = 0; i < array.length(); i++) {
          if (i == boardArea) {
            if (allowPass) {
              add(moves, "pass", array.opt(i));
            }
            continue;
          }
          if (i >= boardArea) {
            continue;
          }
          int[] coords = coordinates(i, boardWidth, boardHeight);
          if (coords != null
              && coords[0] >= 0
              && coords[0] < boardWidth
              && coords[1] >= 0
              && coords[1] < boardHeight
              && isEmpty(stones, boardHeight, coords[0], coords[1])) {
            add(moves, Board.convertCoordinatesToName(coords[0], coords[1]), array.opt(i));
          }
        }
        return moves;
      }
      for (int i = 0; i < array.length(); i++) {
        Object item = array.opt(i);
        if (!(item instanceof JSONArray)) {
          continue;
        }
        JSONArray pair = (JSONArray) item;
        if (pair.length() >= 2) {
          String move = pair.optString(0, "");
          if ((allowPass || !"pass".equalsIgnoreCase(move.trim()))
              && isPlayable(move, stones, boardHeight)) {
            add(moves, move, pair.opt(1));
          }
        }
      }
      return moves;
    }
    if (policy instanceof JSONObject) {
      JSONObject object = (JSONObject) policy;
      for (String key : object.keySet()) {
        if ((allowPass || !"pass".equalsIgnoreCase(key.trim()))
            && isPlayable(key, stones, boardHeight)) {
          add(moves, key, object.opt(key));
        }
      }
    }
    return moves;
  }

  /** What the coach engine found in one position. */
  static PositionReview review(
      JSONObject response, Stone[] stones, int boardWidth, int boardHeight) {
    JSONObject rootInfo = response.optJSONObject("rootInfo");
    double rootLead = rootInfo == null ? Double.NaN : rootInfo.optDouble("scoreLead", Double.NaN);
    double stdev =
        rootInfo == null ? Double.NaN : rootInfo.optDouble("humanScoreStdev", Double.NaN);
    List<JSONObject> infos = new ArrayList<JSONObject>();
    JSONArray moveInfos = response.optJSONArray("moveInfos");
    for (int i = 0; moveInfos != null && i < moveInfos.length(); i++) {
      JSONObject info = moveInfos.optJSONObject(i);
      if (info != null && !info.optString("move", "").trim().isEmpty()) {
        infos.add(info.put("order", info.optInt("order", i)));
      }
    }
    infos.sort(Comparator.comparingInt(info -> info.getInt("order")));
    List<PositionReview.Candidate> candidates = new ArrayList<PositionReview.Candidate>();
    for (JSONObject info : infos) {
      double lead = info.optDouble("scoreLead", info.optDouble("scoreMean", Double.NaN));
      if (Double.isFinite(lead)) {
        candidates.add(
            new PositionReview.Candidate(
                info.getString("move").trim(), info.optInt("visits", 0), lead));
      }
    }
    Map<String, Double> shares = new HashMap<String, Double>();
    Object policy = humanPolicy(response);
    for (HumanLikeMoveSelector.Candidate move :
        policyMoves(policy, boardWidth, boardHeight, stones, true)) {
      shares.merge(normalize(move.move), move.probability, Double::sum);
    }
    return new PositionReview(rootLead, stdev, candidates, shares);
  }

  private static void add(
      List<HumanLikeMoveSelector.Candidate> moves, String move, Object rawProbability) {
    Double probability = probability(rawProbability);
    if (move == null || move.trim().isEmpty() || probability == null || probability <= 0.0) {
      return;
    }
    moves.add(new HumanLikeMoveSelector.Candidate(move.trim(), probability.doubleValue()));
  }

  static boolean isNumeric(JSONArray array) {
    if (array.length() == 0) {
      return false;
    }
    for (int i = 0; i < array.length(); i++) {
      Object value = array.opt(i);
      if (!(value instanceof Number)) {
        return false;
      }
    }
    return true;
  }

  static Double probability(Object value) {
    if (!(value instanceof Number)) {
      return null;
    }
    double probability = ((Number) value).doubleValue();
    if (Double.isNaN(probability) || probability < 0.0) {
      return null;
    }
    return probability;
  }

  static int[] coordinates(int index, int boardWidth, int boardHeight) {
    int x = index % boardWidth;
    int y = (index - x) / boardWidth;
    if (y < 0 || y >= boardHeight) {
      return null;
    }
    return new int[] {x, y};
  }

  private static boolean isPlayable(String move, Stone[] stones, int boardHeight) {
    if (move == null || stones == null || "pass".equalsIgnoreCase(move.trim())) {
      return true;
    }
    int[] coords = Board.convertNameToCoordinates(move.trim());
    return coords != null
        && Board.isValid(coords[0], coords[1])
        && isEmpty(stones, boardHeight, coords[0], coords[1]);
  }

  private static boolean isEmpty(Stone[] stones, int boardHeight, int x, int y) {
    if (stones == null) {
      return true;
    }
    int index = x * boardHeight + y;
    return index >= 0 && index < stones.length && stones[index] == Stone.EMPTY;
  }

  static String normalize(String move) {
    if (move == null) {
      return "";
    }
    String normalized = move.trim();
    return "pass".equalsIgnoreCase(normalized) ? "pass" : normalized.toUpperCase(Locale.ROOT);
  }
}
