package featurecat.lizzie.analysis;

import featurecat.lizzie.rules.BoardHistoryNode;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * What one KataGo search says about the side to move: its top move, whether that is a pass, its
 * winrate and score lead, and what passing would cost in points.
 */
record SearchView(
    String topMove, boolean prefersPass, double winrate, double scoreLead, double passCost) {
  static final SearchView NONE = new SearchView(null, false, Double.NaN, Double.NaN, Double.NaN);

  /** After the opponent passed, passing too ends the game if it costs at most this many points. */
  static final double PASS_TOLERANCE_POINTS = 1.0;

  static SearchView of(JSONObject response) {
    JSONObject rootInfo = response == null ? null : response.optJSONObject("rootInfo");
    String top = response == null ? null : topMove(response);
    boolean pass = prefersPass(response);
    return new SearchView(
        pass || top == null || top.isEmpty() ? null : top,
        pass,
        rootInfo == null ? Double.NaN : rootInfo.optDouble("winrate", Double.NaN),
        rootInfo == null ? Double.NaN : rootInfo.optDouble("scoreLead", Double.NaN),
        passCost(response == null ? null : response.optJSONArray("moveInfos")));
  }

  static boolean prefersPass(JSONObject response) {
    return "pass".equalsIgnoreCase(topMove(response));
  }

  static String topMove(JSONObject response) {
    JSONArray moveInfos = response == null ? null : response.optJSONArray("moveInfos");
    if (moveInfos == null || moveInfos.length() == 0) {
      return null;
    }
    JSONObject topMove = null;
    for (int i = 0; i < moveInfos.length(); i++) {
      JSONObject moveInfo = moveInfos.optJSONObject(i);
      if (moveInfo == null) {
        continue;
      }
      if (moveInfo.optInt("order", i) == 0) {
        topMove = moveInfo;
        break;
      }
    }
    if (topMove == null) {
      topMove = moveInfos.optJSONObject(0);
    }
    return topMove == null ? null : topMove.optString("move", null);
  }

  /** Points the top move gains over passing, NaN when the search did not look at passing. */
  private static double passCost(JSONArray moveInfos) {
    double best = Double.NaN;
    double pass = Double.NaN;
    if (moveInfos != null) {
      for (int i = 0; i < moveInfos.length(); i++) {
        JSONObject info = moveInfos.optJSONObject(i);
        if (info == null) {
          continue;
        }
        double lead = info.optDouble("scoreLead", Double.NaN);
        if (info.optInt("order", i) == 0) {
          best = lead;
        }
        if ("pass".equalsIgnoreCase(info.optString("move", "").trim())) {
          pass = lead;
        }
      }
    }
    return best - pass;
  }

  /**
   * Whether the AI should pass now: KataGo's top move is a pass, or the opponent just passed and
   * passing too gives up at most a point, which ends the game. Between equal moves, such as filling
   * one's own territory under area scoring, KataGo would otherwise play on forever.
   */
  boolean passEnds(BoardHistoryNode positionNode) {
    boolean opponentPassed =
        positionNode != null
            && positionNode.getData() != null
            && positionNode.getData().isPassNode();
    return prefersPass || (opponentPassed && passCost <= PASS_TOLERANCE_POINTS);
  }

  HumanMoveChoice choice(String move, double topShare) {
    return new HumanMoveChoice(move, topShare, winrate, scoreLead);
  }
}
